#include <jni.h>
#include <cstdio>
#include <unistd.h>
#include <llama.h>

#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <cstdint>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

#include <android/log.h>

namespace {

constexpr int32_t kContextTokens = 4096;
constexpr int32_t kMaxPromptTokens = 3072;


constexpr uint32_t kContextGrowth = 256;
constexpr char kLogTag[] = "HyMT2Perf";

struct ModelHandle {
    llama_model * model = nullptr;
    llama_context * context = nullptr;
    uint32_t context_batch_capacity = 0;
    uint32_t context_tokens_capacity = 0;
    int32_t threads = 4;
    int profile = 0;
    int allocated_profile = -1;
    std::vector<llama_token> previous;
    int output_limit() const { return 512 * (1 + profile); }
    uint32_t batch_limit() const { return 64u << profile; }
    std::atomic<bool> cancel_requested{false};

    void unload() {
        if (context) llama_free(context);
        if (model) llama_model_free(model);
        context = nullptr;
        model = nullptr;
        context_batch_capacity = 0;
        context_tokens_capacity = 0;
    }

    ~ModelHandle() { unload(); }
};

std::once_flag g_backend_init;
thread_local std::string g_last_error;
std::mutex g_inference_mutex;

bool should_abort(void * user_data) {
    auto * handle = static_cast<ModelHandle *>(user_data);
    return handle == nullptr || handle->cancel_requested.load(std::memory_order_relaxed);
}

std::string from_jstring(JNIEnv * env, jstring value) {
    if (value == nullptr) return {};
    const jsize length = env->GetStringLength(value);
    const jchar * chars = env->GetStringChars(value, nullptr);
    if (chars == nullptr) return {};

    std::string utf8;
    utf8.reserve(static_cast<size_t>(length) * 3);
    for (jsize i = 0; i < length; ++i) {
        uint32_t codepoint = chars[i];
        if (codepoint >= 0xD800 && codepoint <= 0xDBFF && i + 1 < length) {
            const uint32_t low = chars[i + 1];
            if (low >= 0xDC00 && low <= 0xDFFF) {
                codepoint = 0x10000 + ((codepoint - 0xD800) << 10) + (low - 0xDC00);
                ++i;
            }
        }
        if (codepoint <= 0x7F) {
            utf8.push_back(static_cast<char>(codepoint));
        } else if (codepoint <= 0x7FF) {
            utf8.push_back(static_cast<char>(0xC0 | (codepoint >> 6)));
            utf8.push_back(static_cast<char>(0x80 | (codepoint & 0x3F)));
        } else if (codepoint <= 0xFFFF) {
            utf8.push_back(static_cast<char>(0xE0 | (codepoint >> 12)));
            utf8.push_back(static_cast<char>(0x80 | ((codepoint >> 6) & 0x3F)));
            utf8.push_back(static_cast<char>(0x80 | (codepoint & 0x3F)));
        } else {
            utf8.push_back(static_cast<char>(0xF0 | (codepoint >> 18)));
            utf8.push_back(static_cast<char>(0x80 | ((codepoint >> 12) & 0x3F)));
            utf8.push_back(static_cast<char>(0x80 | ((codepoint >> 6) & 0x3F)));
            utf8.push_back(static_cast<char>(0x80 | (codepoint & 0x3F)));
        }
    }
    env->ReleaseStringChars(value, chars);
    return utf8;
}

jstring to_jstring(JNIEnv * env, const std::string & utf8) {
    std::vector<jchar> utf16;
    utf16.reserve(utf8.size());
    size_t i = 0;
    while (i < utf8.size()) {
        const auto lead = static_cast<uint8_t>(utf8[i++]);
        uint32_t codepoint = lead;
        size_t extra = 0;
        if ((lead & 0xE0) == 0xC0) {
            codepoint = lead & 0x1F;
            extra = 1;
        } else if ((lead & 0xF0) == 0xE0) {
            codepoint = lead & 0x0F;
            extra = 2;
        } else if ((lead & 0xF8) == 0xF0) {
            codepoint = lead & 0x07;
            extra = 3;
        }
        for (size_t j = 0; j < extra && i < utf8.size(); ++j) {
            codepoint = (codepoint << 6) | (static_cast<uint8_t>(utf8[i++]) & 0x3F);
        }
        if (codepoint <= 0xFFFF) {
            utf16.push_back(static_cast<jchar>(codepoint));
        } else {
            codepoint -= 0x10000;
            utf16.push_back(static_cast<jchar>(0xD800 + (codepoint >> 10)));
            utf16.push_back(static_cast<jchar>(0xDC00 + (codepoint & 0x3FF)));
        }
    }
    return env->NewString(utf16.data(), static_cast<jsize>(utf16.size()));
}

void throw_illegal_state(JNIEnv * env, const std::string & message) {
    jclass exception = env->FindClass("java/lang/IllegalStateException");
    if (exception != nullptr) env->ThrowNew(exception, message.c_str());
}

bool tokenize(const llama_vocab * vocab, const std::string & prompt, std::vector<llama_token> & tokens) {
    const int32_t needed = -llama_tokenize(vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()), nullptr, 0, true, true);
    if (needed <= 0 || needed > kMaxPromptTokens) {
        g_last_error = "输入文本过长，请缩短后重试。";
        return false;
    }
    tokens.resize(static_cast<size_t>(needed));
    const int32_t count = llama_tokenize(
        vocab,
        prompt.c_str(),
        static_cast<int32_t>(prompt.size()),
        tokens.data(),
        needed,
        true,
        true
    );
    if (count < 0) {
        g_last_error = "无法对输入文本进行分词。";
        return false;
    }
    tokens.resize(static_cast<size_t>(count));
    return true;
}

// A token may end in the middle of a UTF-8 character.
size_t complete_prefix(const std::string & text) {
    if (text.empty()) return 0;
    size_t i = text.size() - 1;
    while (i > 0 && (text[i] & 0xc0) == 0x80) --i;
    unsigned char b = text[i];
    size_t len = b < 0xc0 ? 1 : b < 0xe0 ? 2 : b < 0xf0 ? 3 : 4;
    return i + len <= text.size() ? text.size() : i;
}

bool ensure_context(ModelHandle * handle, uint32_t prompt_tokens) {
    const uint32_t context_required = std::min(
        prompt_tokens + static_cast<uint32_t>(handle->output_limit()),
        static_cast<uint32_t>(kContextTokens)
    );
    if (handle->context != nullptr &&
        handle->profile == handle->allocated_profile &&
        context_required <= handle->context_tokens_capacity) {
        llama_set_n_threads(handle->context, handle->threads, handle->threads);
        return true;
    }

    const uint32_t batch_capacity = handle->batch_limit();
    const uint32_t context_capacity = ((context_required + kContextGrowth - 1) / kContextGrowth) * kContextGrowth;
    handle->previous.clear();
    handle->allocated_profile = handle->profile;
    if (handle->context != nullptr) {
        llama_free(handle->context);
        handle->context = nullptr;
        handle->context_batch_capacity = 0;
        handle->context_tokens_capacity = 0;
    }

    llama_context_params params = llama_context_default_params();
    params.n_ctx = context_capacity;
    params.n_batch = batch_capacity;
    params.n_ubatch = batch_capacity / 2;
    params.n_threads = handle->threads;
    params.n_threads_batch = handle->threads;
    params.offload_kqv = false;
    params.op_offload = false;
    params.abort_callback = should_abort;
    params.abort_callback_data = handle;
#if !defined(NDEBUG) || defined(HY_BENCHMARK)
    params.no_perf = false;
#endif
    handle->context = llama_init_from_model(handle->model, params);
    if (handle->context == nullptr) return false;

    handle->context_batch_capacity = batch_capacity;
    handle->context_tokens_capacity = context_capacity;
    return true;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_localtranslate_hymt2_NativeLlamaEngine_00024NativeBindings_nativeLoadModel(
    JNIEnv * env,
    jobject,
    jstring model_path,
    jint threads, jboolean lean, jint asset_fd, jlong start
) {
    g_last_error.clear();
    const std::string path = from_jstring(env, model_path);
    if (path.empty() && asset_fd < 0) {
        g_last_error = "模型路径为空。";
        return 0;
    }

    std::lock_guard<std::mutex> lock(g_inference_mutex);
    std::call_once(g_backend_init, [] { llama_backend_init(); });
    auto handle = std::make_unique<ModelHandle>();
    handle->threads = std::clamp(static_cast<int32_t>(threads), 1, 4);
    llama_model_params params = llama_model_default_params();
    params.n_gpu_layers = 0;
    params.load_mode = LLAMA_LOAD_MODE_MMAP;
    (void)lean;
    params.use_extra_bufts = false;
    if (asset_fd >= 0) {
        // GGUF parses absolute offsets. The release packaging script aligns
        // uncompressed assets so the embedded tensor padding stays valid.
        if (start < 0 || start % 64 != 0) return 0;
        int fd = dup(asset_fd);
        if (fd < 0) return 0;
        FILE * raw = fdopen(fd, "rb");
        if (!raw) { close(fd); return 0; }
        std::unique_ptr<FILE, decltype(&fclose)> file(raw, fclose);
        if (fseeko(raw, start, SEEK_SET) != 0) return 0;
        handle->model = llama_model_load_from_file_ptr(raw, params);
    } else {
        handle->model = llama_model_load_from_file(path.c_str(), params);
    }
    if (!handle->model) {
        g_last_error = "llama.cpp 无法载入模型文件。";
        return 0;
    }
    __android_log_print(ANDROID_LOG_INFO, kLogTag, "translation_backend=CPU threads=%d", handle->threads);
    return reinterpret_cast<jlong>(handle.release());
}

extern "C" JNIEXPORT void JNICALL
Java_com_localtranslate_hymt2_NativeLlamaEngine_00024NativeBindings_nativeClearCancel(
    JNIEnv *,
    jobject,
    jlong raw_handle
) {
    auto * handle = reinterpret_cast<ModelHandle *>(raw_handle);
    if (handle != nullptr) handle->cancel_requested.store(false, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL
Java_com_localtranslate_hymt2_NativeLlamaEngine_00024NativeBindings_nativeCancelModel(
    JNIEnv *,
    jobject,
    jlong raw_handle
) {
    auto * handle = reinterpret_cast<ModelHandle *>(raw_handle);
    if (handle != nullptr) handle->cancel_requested.store(true, std::memory_order_relaxed);
}

namespace {
enum class TranslationResult { success, truncated, input_error, backend_error, cancelled };

TranslationResult translate_prompt(JNIEnv * env, jobject listener, ModelHandle * handle, const std::string & prompt, std::string & result) {
    const llama_vocab * vocab = llama_model_get_vocab(handle->model);
    std::vector<llama_token> prompt_tokens;
    if (!tokenize(vocab, prompt, prompt_tokens) || prompt_tokens.size() + handle->output_limit() > (1024u << handle->profile)) {
        return TranslationResult::truncated;
    }

#if !defined(NDEBUG) || defined(HY_BENCHMARK)
    const auto context_started = std::chrono::steady_clock::now();
    const bool context_reused = handle->context != nullptr && prompt_tokens.size() <= handle->context_batch_capacity;
#endif
    if (!ensure_context(handle, static_cast<uint32_t>(prompt_tokens.size()))) {
        g_last_error = "无法为本次翻译分配推理上下文，请关闭其他应用后重试。";
        return TranslationResult::backend_error;
    }
#if !defined(NDEBUG) || defined(HY_BENCHMARK)
    const auto context_setup_us = std::chrono::duration_cast<std::chrono::microseconds>(
        std::chrono::steady_clock::now() - context_started
    ).count();
#endif
    // Keep only an exactly matching causal prefix. Decode at least one token for logits.
    auto mem = llama_get_memory(handle->context);
    size_t shared = 0;
    while (shared + 1 < prompt_tokens.size() && shared < handle->previous.size() &&
           prompt_tokens[shared] == handle->previous[shared]) ++shared;
    if (!shared || !llama_memory_seq_rm(mem, 0, static_cast<llama_pos>(shared), -1)) {
        llama_memory_clear(mem, false);
        shared = 0;
    }
    handle->previous.clear();
    llama_perf_context_reset(handle->context);

    jclass type = env->GetObjectClass(listener);
    jmethodID emit = env->GetMethodID(type, "onText", "(Ljava/lang/String;)V");
    if (!emit) return TranslationResult::backend_error;
    auto last = std::chrono::steady_clock::now() - std::chrono::seconds(1);
    llama_sampler_chain_params sampler_params = llama_sampler_chain_default_params();
    llama_sampler * sampler = llama_sampler_chain_init(sampler_params);
    const int32_t vocab_size = llama_vocab_n_tokens(vocab);
    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(20));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.6f, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.7f));
    llama_sampler_chain_add(sampler, llama_sampler_init_penalties(vocab_size, 64, 1.05f, 0.0f, 0.0f));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    llama_batch batch{};
    size_t cursor = shared;
    TranslationResult status = TranslationResult::truncated;
    llama_token sampled_token = LLAMA_TOKEN_NULL;
    std::array<char, 256> piece{};
    std::vector<char> expanded_piece;
    for (int32_t generated = 0; generated < handle->output_limit(); ++generated) {
        if (handle->cancel_requested.load(std::memory_order_relaxed)) {
            g_last_error = "本次翻译已取消。";
            status = TranslationResult::cancelled;
            break;
        }
        if (cursor < prompt_tokens.size()) {
            const size_t count = std::min<size_t>(handle->context_batch_capacity, prompt_tokens.size()-cursor);
            batch = llama_batch_get_one(prompt_tokens.data()+cursor, static_cast<int32_t>(count));
            cursor += count;
        }
        if (llama_decode(handle->context, batch) != 0) {
            const bool cancelled = handle->cancel_requested.load(std::memory_order_relaxed);
            g_last_error = cancelled ? "本次翻译已取消。" : "模型推理失败；请缩短文本或重启应用后重试。";
            status = cancelled ? TranslationResult::cancelled : TranslationResult::backend_error;
            break;
        }

        if (cursor < prompt_tokens.size()) { --generated; continue; }
        sampled_token = llama_sampler_sample(sampler, handle->context, -1);
        if (llama_vocab_is_eog(vocab, sampled_token)) {
            status = TranslationResult::success;
            break;
        }

        int32_t piece_size = llama_token_to_piece(vocab, sampled_token, piece.data(), static_cast<int32_t>(piece.size()), 0, false);
        if (piece_size < 0) {
            expanded_piece.resize(static_cast<size_t>(-piece_size));
            piece_size = llama_token_to_piece(vocab, sampled_token, expanded_piece.data(), static_cast<int32_t>(expanded_piece.size()), 0, false);
            if (piece_size > 0) result.append(expanded_piece.data(), static_cast<size_t>(piece_size));
        } else if (piece_size > 0) {
            result.append(piece.data(), static_cast<size_t>(piece_size));
        }
        auto now = std::chrono::steady_clock::now();
        if (now - last >= std::chrono::milliseconds(55)) {
            jstring partial = to_jstring(env, result.substr(0, complete_prefix(result)));
            if (partial) {
                env->CallVoidMethod(listener, emit, partial);
                env->DeleteLocalRef(partial);
            }
            if (env->ExceptionCheck()) { status = TranslationResult::backend_error; break; }
            last = now;
        }
        batch = llama_batch_get_one(&sampled_token, 1);
    }

#if !defined(NDEBUG) || defined(HY_BENCHMARK)
    const llama_perf_context_data perf = llama_perf_context(handle->context);
    const double prompt_tokens_per_second = perf.t_p_eval_ms > 0.0 ? perf.n_p_eval * 1000.0 / perf.t_p_eval_ms : 0.0;
    const double generated_tokens_per_second = perf.t_eval_ms > 0.0 ? perf.n_eval * 1000.0 / perf.t_eval_ms : 0.0;
    __android_log_print(
        ANDROID_LOG_INFO,
        kLogTag,
        "context_setup_ms=%lld reused=%d context_tokens=%u prompt_tokens=%d prompt_ms=%.1f prompt_tps=%.2f generated_tokens=%d generation_ms=%.1f generation_tps=%.2f threads=%d",
        static_cast<long long>(context_setup_us / 1000),
        context_reused ? 1 : 0,
        llama_n_ctx(handle->context),
        perf.n_p_eval,
        perf.t_p_eval_ms,
        prompt_tokens_per_second,
        perf.n_eval,
        perf.t_eval_ms,
        generated_tokens_per_second,
        handle->threads
    );
#endif

    llama_sampler_free(sampler);

    if (status != TranslationResult::success) return status;
    handle->previous = prompt_tokens;
    if (result.empty()) {
        g_last_error = "模型返回空译文，请更换目标语言或缩短文本。";
        return TranslationResult::input_error;
    }
    return TranslationResult::success;
}
} // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_localtranslate_hymt2_NativeLlamaEngine_00024NativeBindings_nativeCount(
    JNIEnv * env, jobject, jlong raw, jstring input
) {
    auto * handle = reinterpret_cast<ModelHandle *>(raw);
    auto text = from_jstring(env, input);
    return -llama_tokenize(llama_model_get_vocab(handle->model), text.data(), text.size(), nullptr, 0, true, true);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localtranslate_hymt2_NativeLlamaEngine_00024NativeBindings_nativeTranslate(
    JNIEnv * env, jobject, jlong raw_handle, jstring text_value, jstring source_value, jstring target_value, jint threads, jint profile, jobject listener
) {
    g_last_error.clear();
    const std::string source = from_jstring(env, text_value);
    const std::string source_language = from_jstring(env, source_value);
    const std::string target = from_jstring(env, target_value);
    if (source.empty() || source_language.empty() || target.empty()) {
        throw_illegal_state(env, "翻译内容或语言为空。");
        return nullptr;
    }
    // llama_tokenize adds BOS. Keep the model's user and assistant markers intact.
    const std::string prompt = "<｜hy_User｜>将以下" + source_language + "文本翻译为 " + target +
        "，注意只需要输出翻译后的结果，不要额外解释：\n" + source + "<｜hy_Assistant｜>";

    std::lock_guard<std::mutex> lock(g_inference_mutex);
    auto * handle = reinterpret_cast<ModelHandle *>(raw_handle);
    if (!handle || !handle->model) {
        throw_illegal_state(env, "本地模型尚未载入。");
        return nullptr;
    }
    std::string result;
    handle->threads = std::clamp(static_cast<int32_t>(threads), 1, 4);
    handle->profile = std::clamp<int>(profile, 0, 2);
    auto status = translate_prompt(env, listener, handle, prompt, result);
    if (env->ExceptionCheck() || status == TranslationResult::truncated) return nullptr;
    if (status != TranslationResult::success) {
        throw_illegal_state(env, g_last_error);
        return nullptr;
    }
    return to_jstring(env, result);
}

extern "C" JNIEXPORT void JNICALL
Java_com_localtranslate_hymt2_NativeLlamaEngine_00024NativeBindings_nativeReleaseModel(
    JNIEnv *,
    jobject,
    jlong raw_handle
) {
    auto * handle = reinterpret_cast<ModelHandle *>(raw_handle);
    if (handle == nullptr) return;
    std::lock_guard<std::mutex> lock(g_inference_mutex);
    delete handle;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localtranslate_hymt2_NativeLlamaEngine_00024NativeBindings_nativeLastError(
    JNIEnv * env,
    jobject
) {
    return to_jstring(env, g_last_error);
}
