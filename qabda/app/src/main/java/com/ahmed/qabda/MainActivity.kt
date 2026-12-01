package com.ahmed.qabda

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF061226)
private val Panel = Color(0xFF102746)
private val Cyan = Color(0xFF27D8FF)
private val Gold = Color(0xFFFFC857)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { QabdaHome() }
    }
}

@Composable
fun QabdaHome() {
    var enabled by remember { mutableStateOf(false) }
    val infinite = rememberInfiniteTransition(label = "glow")
    val pulse by infinite.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "pulse")
    MaterialTheme(colorScheme = darkColorScheme(primary = Cyan, secondary = Gold, background = Night)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF061226), Color(0xFF0A2142), Color(0xFF030A16))))) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("قبضة", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black)
                        Text("Q A B D A", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                    }
                    Surface(shape = CircleShape, color = Panel, modifier = Modifier.size(46.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Settings, null, tint = Color.White) }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Box(Modifier.fillMaxWidth().height(238.dp).clip(RoundedCornerShape(30.dp)).background(Brush.radialGradient(listOf(Color(0xFF164C7B), Night))), contentAlignment = Alignment.Center) {
                    Box(Modifier.size((164 * pulse).dp).border(2.dp, Cyan.copy(alpha = .8f), CircleShape).padding(12.dp).border(1.dp, Gold.copy(alpha = .7f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.BackHand, null, tint = Cyan, modifier = Modifier.size(78.dp))
                    }
                    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (enabled) "وضع الاستعداد مفعّل" else "انقل صورك بإيماءة", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("أمسك الصورة… وألقها إلى الهاتف الآخر", color = Color(0xFFB8D7EA), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionCard("إرسال", "القبض لالتقاط الصورة", Icons.Rounded.NearMe, Modifier.weight(1f))
                    ActionCard("استقبال", "فتح الكف للاستقبال", Icons.Rounded.WavingHand, Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Panel.copy(alpha = .95f)), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.BluetoothSearching, null, tint = Cyan)
                            Spacer(Modifier.width(10.dp))
                            Text("الأجهزة القريبة", color = Color.White, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Box(Modifier.size(9.dp).background(if (enabled) Color(0xFF42E695) else Gold, CircleShape))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(if (enabled) "واجهة الاستعداد مفعّلة على هذا الهاتف" else "فعّل الوضع لبدء إعداد الاتصال", color = Color(0xFFB8C9DB), fontSize = 12.sp)
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = { enabled = !enabled }, modifier = Modifier.fillMaxWidth().height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = if (enabled) Color(0xFF174B57) else Color(0xFF087CA8)), shape = RoundedCornerShape(16.dp)) {
                            Icon(Icons.Rounded.Wifi, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (enabled) "إيقاف وضع الاستعداد" else "تفعيل قبضة", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Feature(Icons.Rounded.Security, "حماية")
                    Feature(Icons.Rounded.Wifi, "لاسلكي")
                    Feature(Icons.Rounded.BackHand, "إيماءات")
                }
                Spacer(Modifier.weight(1f))
                Text("إعداد وتطوير أحمد الغنام", color = Gold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
            }
        }
    }
}

@Composable
private fun ActionCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Card(modifier = modifier.height(112.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Cyan, modifier = Modifier.size(29.dp))
            Spacer(Modifier.height(6.dp))
            Text(title, color = Color.White, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFFB8C9DB), fontSize = 10.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Feature(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Gold, modifier = Modifier.size(21.dp))
        Text(label, color = Color(0xFFB8C9DB), fontSize = 10.sp)
    }
}