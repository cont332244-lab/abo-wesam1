package com.ahmed.qabda

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.content.ContextCompat

private val Night = Color(0xFF061226)
private val Panel = Color(0xFF102746)
private val Cyan = Color(0xFF27D8FF)
private val Gold = Color(0xFFFFC857)

class MainActivity : ComponentActivity() {
    private var statusCallback: ((String) -> Unit)? = null
    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            intent?.getStringExtra(QabdaCameraService.EXTRA_STATUS)?.let { statusCallback?.invoke(it) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingShare(intent)
        setContent {
            QabdaHome(
                hasImage = { !getSharedPreferences("qabda", MODE_PRIVATE).getString("selected_image", null).isNullOrBlank() },
                onStart = { requestAndStart() },
                onStop = { stopService(Intent(this, QabdaCameraService::class.java).setAction(QabdaCameraService.ACTION_STOP)) },
                onImage = { uri -> persistImage(uri) },
                registerStatus = { callback -> statusCallback = callback }
            )
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(this, statusReceiver, IntentFilter(QabdaCameraService.ACTION_STATUS), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStop() {
        try { unregisterReceiver(statusReceiver) } catch (_: Exception) {}
        statusCallback = null
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShare(intent)
    }

    @Suppress("DEPRECATION")
    private fun handleIncomingShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val uri = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else (intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)
            uri?.let { persistImage(it); statusCallback?.invoke("وصلت صورة من الاستديو وأصبحت جاهزة للإرسال بالقبضة") }
        } else if (intent?.action == Intent.ACTION_SEND_MULTIPLE && intent.type?.startsWith("image/") == true) {
            val uris = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else (intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))
            uris?.firstOrNull()?.let { persistImage(it); statusCallback?.invoke("تم تجهيز أول صورة من الصور المحددة للإرسال") }
        }
    }

    private fun persistImage(uri: Uri) {
        try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
        getSharedPreferences("qabda", MODE_PRIVATE).edit().putString("selected_image", uri.toString()).apply()
    }

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.CAMERA] == true) {
            ContextCompat.startForegroundService(this, Intent(this, QabdaCameraService::class.java).setAction(QabdaCameraService.ACTION_START))
        } else {
            statusCallback?.invoke("يلزم السماح بالكاميرا لتشغيل اكتشاف الإيماءات")
        }
    }

    private fun requestAndStart() {
        val permissions = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= 33) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        if (Build.VERSION.SDK_INT >= 31) {
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            permissions.add(Manifest.permission.BLUETOOTH_ADVERTISE)
        } else {
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= 33) permissions.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        permissionLauncher.launch(permissions.toTypedArray())
    }
}

@Composable
fun QabdaHome(
    hasImage: () -> Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onImage: (Uri) -> Unit,
    registerStatus: (((String) -> Unit) -> Unit)
) {
    var enabled by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(hasImage()) }
    var status by remember { mutableStateOf("اختر صورة أو شاركها إلى قبضة، ثم فعّل الخدمة على الهاتفين") }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onImage(uri)
            selected = true
            status = "تم اختيار الصورة. اقبض يدك لإرسالها بعد اتصال الهاتفين"
        }
    }
    SideEffect { registerStatus { message ->
        status = message
        if (message.contains("وصلت صورة") || message.contains("تم تجهيز") || message.contains("تم اختيار الصورة")) selected = true
        if (message.contains("تعمل") || message.contains("اتصل الهاتف")) enabled = true
        if (message.contains("تعذر بدء الخدمة")) enabled = false
    } }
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
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Security, null, tint = Cyan) }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Box(Modifier.fillMaxWidth().height(218.dp).clip(RoundedCornerShape(30.dp)).background(Brush.radialGradient(listOf(Color(0xFF164C7B), Night))), contentAlignment = Alignment.Center) {
                    Box(Modifier.size((158 * pulse).dp).border(2.dp, Cyan.copy(alpha = .8f), CircleShape).padding(12.dp).border(1.dp, Gold.copy(alpha = .7f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.BackHand, null, tint = Cyan, modifier = Modifier.size(76.dp))
                    }
                    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (enabled) "قبضة قيد التشغيل" else "انقل صورك بإيماءة", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("قبضة للإرسال • كف مفتوح للاستقبال", color = Color(0xFFB8D7EA), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(15.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Image, null, tint = Cyan)
                            Spacer(Modifier.width(9.dp))
                            Text(if (selected) "الصورة جاهزة للإرسال" else "اختر صورة من الاستديو أو شاركها إلى قبضة", color = Color.White, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Icon(if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.AddPhotoAlternate, null, tint = if (selected) Color(0xFF42E695) else Gold)
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = { imagePicker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.PhotoLibrary, null)
                            Spacer(Modifier.width(8.dp))
                            Text("اختيار صورة")
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionCard("إرسال", "اقبض يدك بعد الاتصال", Icons.Rounded.NearMe, Modifier.weight(1f))
                    ActionCard("استقبال", "افتح كفك لحفظ الصورة", Icons.Rounded.WavingHand, Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Panel.copy(alpha = .95f)), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.BluetoothSearching, null, tint = Cyan)
                            Spacer(Modifier.width(10.dp))
                            Text("الأجهزة القريبة", color = Color.White, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Box(Modifier.size(9.dp).background(if (enabled) Color(0xFF42E695) else Gold, CircleShape))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(status, color = Color(0xFFB8C9DB), fontSize = 12.sp)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            if (enabled) {
                                onStop()
                                enabled = false
                                status = "تم طلب إيقاف الخدمة"
                            } else {
                                status = "جارٍ طلب الأذونات وتشغيل الكاميرا والاتصال..."
                                onStart()
                            }
                        }, modifier = Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = if (enabled) Color(0xFF174B57) else Color(0xFF087CA8)), shape = RoundedCornerShape(16.dp)) {
                            Icon(if (enabled) Icons.Rounded.Stop else Icons.Rounded.Wifi, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (enabled) "إيقاف قبضة" else "تفعيل قبضة", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("إعداد وتطوير أحمد الغنام", color = Gold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
            }
        }
    }
}

@Composable
private fun ActionCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Card(modifier = modifier.height(94.dp), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Cyan, modifier = Modifier.size(27.dp))
            Spacer(Modifier.height(5.dp))
            Text(title, color = Color.White, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFFB8C9DB), fontSize = 10.sp, textAlign = TextAlign.Center)
        }
    }
}