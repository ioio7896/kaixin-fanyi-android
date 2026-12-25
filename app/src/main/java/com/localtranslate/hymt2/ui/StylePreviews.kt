package com.localtranslate.hymt2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ==========================================
// 方案 1：极致现代灵动风 (Modern Minimalist & Clean AI Tech)
// ==========================================
@Preview(name = "方案1: 极致现代灵动风", widthDp = 380, heightDp = 720, showBackground = true)
@Composable
fun PreviewStyle1_ModernAI() {
    val bgGrad = Brush.verticalGradient(listOf(Color(0xFFF8FAFC), Color(0xFFF1F5F9)))
    val indigoPrimary = Color(0xFF4F46E5)
    val indigoContainer = Color(0xFFEEF2FF)

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().background(bgGrad).padding(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Header
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("HY2 翻译", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).background(Color(0xFF10B981), CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text("离线 AI 模型就绪", fontSize = 12.sp, color = Color(0xFF64748B))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .background(Color.White, CircleShape)
                            .border(1.dp, Color(0xFFE2E8F0), CircleShape)
                            .padding(8.dp)
                    ) {
                        Icon(painterResource(R.drawable.ic_settings), contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(20.dp))
                    }
                }

                // 胶囊式语言切换器
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("中文 (简体)", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = indigoPrimary)
                        Box(
                            modifier = Modifier
                                .background(indigoContainer, CircleShape)
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("⇄", color = indigoPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Text("英文 (English)", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color(0xFF334155))
                    }
                }

                // 原文输入卡片
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("原文", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF94A3B8))
                            Spacer(Modifier.weight(1f))
                            Text("清空", fontSize = 13.sp, color = Color(0xFF94A3B8))
                        }
                        Text("欢迎使用 HY2 本地离线翻译软件！所有数据完全在手机端运行，安全无广告。", fontSize = 15.sp, color = Color(0xFF1E293B), lineHeight = 24.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(shape = RoundedCornerShape(12.dp), color = indigoContainer) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_voice), contentDescription = null, tint = indigoPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("语音输入", fontSize = 12.sp, color = indigoPrimary, fontWeight = FontWeight.Medium)
                                }
                            }
                            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF1F5F9)) {
                                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(R.drawable.ic_volume), contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("朗读", fontSize = 12.sp, color = Color(0xFF475569), fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }

                // 渐变翻译按钮
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .background(
                            Brush.horizontalGradient(listOf(Color(0xFF4F46E5), Color(0xFF6366F1))),
                            shape = RoundedCornerShape(18.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text("立即翻译", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }

                // 译文结果卡片
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF2FF)),
                    border = BorderStroke(1.dp, Color(0xFFC7D2FE)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("译文 · English", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = indigoPrimary)
                        Text("Welcome to HY2 local offline translation software! All data runs completely on the phone, secure and ad-free.", fontSize = 16.sp, color = Color(0xFF1E1B4B), fontWeight = FontWeight.Medium, lineHeight = 24.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(painterResource(R.drawable.ic_volume), contentDescription = null, tint = indigoPrimary, modifier = Modifier.size(20.dp))
                            Icon(painterResource(R.drawable.ic_copy), contentDescription = null, tint = indigoPrimary, modifier = Modifier.size(20.dp))
                            Icon(painterResource(R.drawable.ic_more), contentDescription = null, tint = indigoPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 方案 2：Material 3 Expressive / 动态柔和风
// ==========================================
@Preview(name = "方案2: Material 3 动态柔和风", widthDp = 380, heightDp = 720, showBackground = true)
@Composable
fun PreviewStyle2_MaterialYou() {
    val m3Surface = Color(0xFFF4F5F0)
    val m3Primary = Color(0xFF006A60)
    val m3PrimaryContainer = Color(0xFF9CF1E5)
    val m3OnPrimaryContainer = Color(0xFF00201C)
    val m3CardBg = Color(0xFFFFFFFF)

    Surface(modifier = Modifier.fillMaxSize(), color = m3Surface) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Header
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("HY2 翻译", fontSize = 24.sp, fontWeight = FontWeight.Normal, color = Color(0xFF191C1B))
                    Text("离线 AI 引擎就绪 · 内容留在本机", fontSize = 12.sp, color = Color(0xFF3F4946))
                }
                IconButton(onClick = {}) {
                    Icon(painterResource(R.drawable.ic_settings), contentDescription = null, tint = m3Primary)
                }
            }

            // Material 3 FilterChip 语言选择
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(16.dp), color = m3PrimaryContainer, modifier = Modifier.weight(1f)) {
                    Text("中文 (简体)", modifier = Modifier.padding(vertical = 12.dp, horizontal = 16.dp), color = m3OnPrimaryContainer, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                }
                Text("➔", color = m3Primary, modifier = Modifier.padding(horizontal = 8.dp), fontWeight = FontWeight.Bold)
                Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFFE1E4DF), modifier = Modifier.weight(1f)) {
                    Text("英文", modifier = Modifier.padding(vertical = 12.dp, horizontal = 16.dp), color = Color(0xFF3F4946), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                }
            }

            // 原文卡片 M3 Large Corner
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = m3CardBg),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("原文", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = m3Primary)
                    Text("欢迎使用 HY2 本地离线翻译软件！所有数据完全在手机端运行，安全无广告。", fontSize = 15.sp, color = Color(0xFF191C1B), lineHeight = 22.sp)
                }
            }

            // M3 大圆角大按钮
            Button(
                onClick = {},
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = m3Primary)
            ) {
                Text("翻译", fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }

            // 结果卡片
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE4F2EE)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("译文 · 英文", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = m3Primary)
                    Text("Welcome to HY2 local offline translation software! All data runs completely on the phone, secure and ad-free.", fontSize = 15.sp, color = Color(0xFF00201C), lineHeight = 22.sp)
                }
            }
        }
    }
}

// ==========================================
// 方案 3：极客沉浸深色风 (Cyber Minimalist / OLED Dark)
// ==========================================
@Preview(name = "方案3: 极客沉浸深色风", widthDp = 380, heightDp = 720, showBackground = true)
@Composable
fun PreviewStyle3_CyberDark() {
    val oledBg = Color(0xFF0B0F17)
    val cyanAccent = Color(0xFF00F2FE)
    val cardBg = Color(0xFF131924)
    val borderColor = Color(0xFF1E2738)

    Surface(modifier = Modifier.fillMaxSize(), color = oledBg) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Header
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("HY2 TRANSLATE", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.White, letterSpacing = 1.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(6.dp).background(cyanAccent, CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text("HY-MT2-1.8B · OFFLINE READY", fontSize = 10.sp, color = cyanAccent, fontWeight = FontWeight.Bold)
                    }
                }
                Icon(painterResource(R.drawable.ic_settings), contentDescription = null, tint = Color(0xFF94A3B8))
            }

            // 极客科技感语言框
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("中文 (简体)", color = cyanAccent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("⚡ ⇄ ⚡", color = Color(0xFF64748B), fontSize = 12.sp)
                    Text("ENGLISH", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            // 原文卡片
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("SOURCE TEXT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                    Text("欢迎使用 HY2 本地离线翻译软件！所有数据完全在手机端运行，安全无广告。", fontSize = 15.sp, color = Color(0xFFE2E8F0), lineHeight = 22.sp)
                }
            }

            // 荧光按钮
            Button(
                onClick = {},
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = cyanAccent)
            ) {
                Text("TRANSLATE NOW", color = Color(0xFF0B0F17), fontWeight = FontWeight.Black, fontSize = 15.sp)
            }

            // 译文卡片
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF162032)),
                border = BorderStroke(1.dp, Color(0xFF00F2FE).copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("RESULT · ENGLISH", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cyanAccent)
                    Text("Welcome to HY2 local offline translation software! All data runs completely on the phone, secure and ad-free.", fontSize = 15.sp, color = Color.White, lineHeight = 22.sp)
                }
            }
        }
    }
}
