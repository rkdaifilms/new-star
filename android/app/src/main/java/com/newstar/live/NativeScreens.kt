package com.newstar.live

import android.content.Context
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.video.PendingRecording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.io.File
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.webkit.MimeTypeMap
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.os.Handler
import android.os.Looper
import java.util.Locale
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.audio.ToInt16PcmAudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.SurfaceViewRenderer
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.Crop
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.TextOverlay
import androidx.media3.effect.StaticOverlaySettings
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.BackgroundColorSpan
import android.text.style.AbsoluteSizeSpan
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import androidx.work.WorkManager
import androidx.work.WorkInfo
import androidx.compose.runtime.livedata.observeAsState

@Composable
fun NativeAuthScreen(onSignedIn: (NativeSession) -> Unit, onGoogleSignIn: () -> Unit, referrerId: String? = null) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var signup by remember { mutableStateOf(false) }
    var step by remember { mutableStateOf("form") }
    var recovery by remember { mutableStateOf<NativeSession?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val heroPulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "new-star-welcome-depth")
        .animateFloat(initialValue = 1f, targetValue = 1.018f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                animation = tween(1900, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
            ), label = "welcome-scale")
    val ink = androidx.compose.ui.graphics.Color(0xFFF8F5FF)
    val gold = androidx.compose.ui.graphics.Color(0xFFFFCF78)
    val pink = androidx.compose.ui.graphics.Color(0xFFFF78B7)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = ink, unfocusedTextColor = ink, cursorColor = gold,
        focusedBorderColor = gold, unfocusedBorderColor = androidx.compose.ui.graphics.Color(0xFF77718F),
        focusedLabelColor = gold, unfocusedLabelColor = androidx.compose.ui.graphics.Color(0xFFC8C0DA),
        focusedContainerColor = androidx.compose.ui.graphics.Color(0xFF19172F),
        unfocusedContainerColor = androidx.compose.ui.graphics.Color(0xFF19172F)
    )
    if (step == "recovery_password" && recovery != null) {
        NativePasswordRecoveryScreen(recovery!!) { onSignedIn(recovery!!) }
        return
    }
    Box(Modifier.fillMaxSize().background(
        androidx.compose.ui.graphics.Brush.linearGradient(listOf(
            androidx.compose.ui.graphics.Color(0xFF080D24),
            androidx.compose.ui.graphics.Color(0xFF241044),
            androidx.compose.ui.graphics.Color(0xFF101A3A),
            androidx.compose.ui.graphics.Color(0xFF090D20)
        ))
    )) {
        Box(Modifier.align(Alignment.TopEnd).padding(16.dp).size(190.dp).background(
            androidx.compose.ui.graphics.Brush.radialGradient(listOf(pink.copy(alpha=.22f), androidx.compose.ui.graphics.Color.Transparent)), CircleShape))
        Box(Modifier.align(Alignment.BottomStart).padding(8.dp).size(220.dp).background(
            androidx.compose.ui.graphics.Brush.radialGradient(listOf(gold.copy(alpha=.15f), androidx.compose.ui.graphics.Color.Transparent)), CircleShape))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal=22.dp, vertical=16.dp),
            horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center
        ) {
            androidx.compose.animation.AnimatedVisibility(true,
                enter=androidx.compose.animation.fadeIn(tween(550)) +
                    androidx.compose.animation.scaleIn(initialScale=.82f, animationSpec=tween(650))) {
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth()
                            .graphicsLayer(shadowElevation=36f, shape=RoundedCornerShape(30.dp), clip=false,
                                scaleX=heroPulse, scaleY=heroPulse)
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(androidx.compose.ui.graphics.Color(0xFFFFE6A1),
                                        androidx.compose.ui.graphics.Color(0xFF9A5C19),
                                        androidx.compose.ui.graphics.Color(0xFFFFD36E))
                                ), RoundedCornerShape(30.dp)
                            ).padding(2.dp)
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(androidx.compose.ui.graphics.Color(0xFF35204F),
                                        androidx.compose.ui.graphics.Color(0xFF111A38),
                                        androidx.compose.ui.graphics.Color(0xFF25113D))
                                ), RoundedCornerShape(28.dp)
                            ).padding(horizontal=18.dp, vertical=20.dp),
                        contentAlignment=Alignment.Center
                    ) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(92.dp)
                                    .graphicsLayer(shadowElevation=32f, rotationX=8f, rotationY=(-8f))
                                    .background(
                                        androidx.compose.ui.graphics.Brush.linearGradient(
                                            listOf(androidx.compose.ui.graphics.Color(0xFFFFF0B8),
                                                androidx.compose.ui.graphics.Color(0xFFD58A25),
                                                androidx.compose.ui.graphics.Color(0xFF7B3E13))
                                        ), RoundedCornerShape(28.dp)
                                    ).padding(2.dp)
                                    .background(androidx.compose.ui.graphics.Color(0xFF25163E), RoundedCornerShape(26.dp)),
                                contentAlignment=Alignment.Center
                            ) {
                                AndroidView(
                                    factory = { viewContext ->
                                        android.widget.ImageView(viewContext).apply {
                                            setImageResource(R.mipmap.ic_launcher)
                                            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                                            contentDescription = "New Star app icon"
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize().padding(5.dp)
                                )
                            }
                            Spacer(Modifier.height(15.dp))
                            Text("Welcome to New Star", color=androidx.compose.ui.graphics.Color(0xFFFFE6A1),
                                style=MaterialTheme.typography.headlineSmall.copy(
                                    shadow=androidx.compose.ui.graphics.Shadow(
                                        color=gold.copy(alpha=.78f), blurRadius=22f
                                    )
                                ),
                                fontWeight=androidx.compose.ui.text.font.FontWeight.ExtraBold,
                                textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(Modifier.height(5.dp))
                            Text("YOUR CREATOR JOURNEY STARTS HERE",
                                color=androidx.compose.ui.graphics.Color(0xFFFFE0A0),
                                fontSize=10.sp, fontWeight=androidx.compose.ui.text.font.FontWeight.Bold,
                                letterSpacing=1.1.sp)
                            Text("CREATE  •  CONNECT  •  SHINE",
                                color=androidx.compose.ui.graphics.Color(0xFFF5D69A),
                                fontSize=11.sp, fontWeight=androidx.compose.ui.text.font.FontWeight.Bold)
                            Spacer(Modifier.height(16.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                Button(onClick={signup=false;step="form";message=""},
                                    modifier=Modifier.weight(1f).height(46.dp),
                                    shape=RoundedCornerShape(14.dp),
                                    colors=ButtonDefaults.buttonColors(containerColor=gold,contentColor=androidx.compose.ui.graphics.Color(0xFF24152F)),
                                    elevation=ButtonDefaults.buttonElevation(defaultElevation=12.dp,pressedElevation=2.dp)
                                ) { Text("Login",fontWeight=androidx.compose.ui.text.font.FontWeight.ExtraBold) }
                                Button(onClick={signup=true;step="form";message=""},
                                    modifier=Modifier.weight(1f).height(46.dp),
                                    shape=RoundedCornerShape(14.dp),
                                    colors=ButtonDefaults.buttonColors(containerColor=androidx.compose.ui.graphics.Color(0xFFDB8AB8),contentColor=androidx.compose.ui.graphics.Color(0xFF25132E)),
                                    elevation=ButtonDefaults.buttonElevation(defaultElevation=12.dp,pressedElevation=2.dp)
                                ) { Text("Sign Up",fontWeight=androidx.compose.ui.text.font.FontWeight.ExtraBold) }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Column(Modifier.fillMaxWidth().background(
                androidx.compose.ui.graphics.Brush.linearGradient(listOf(
                    androidx.compose.ui.graphics.Color(0xE52C2450), androidx.compose.ui.graphics.Color(0xE8141B38)
                )), RoundedCornerShape(28.dp)).padding(20.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                if (step == "form") {
                    Row(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color(0xFF11152F), RoundedCornerShape(16.dp)).padding(4.dp)) {
                        listOf(false,true).forEach { tab ->
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(
                                if (signup==tab) androidx.compose.ui.graphics.Brush.linearGradient(listOf(gold,pink))
                                else androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color.Transparent,androidx.compose.ui.graphics.Color.Transparent))
                            ).clickable(enabled=!busy) { signup=tab; message=""; confirm="" }.padding(12.dp),
                                contentAlignment=Alignment.Center) {
                                Text(if(tab) "Sign Up" else "Login",
                                    color=if(signup==tab) androidx.compose.ui.graphics.Color(0xFF24152F) else ink,
                                    fontWeight=androidx.compose.ui.text.font.FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(if(signup) "अपना नया अकाउंट बनाएँ" else "अपने अकाउंट में वापस आएँ",
                        color=ink, style=MaterialTheme.typography.titleLarge, fontWeight=androidx.compose.ui.text.font.FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    if(signup) {
                        OutlinedTextField(name,{name=it.take(80)},Modifier.fillMaxWidth(),label={Text("पूरा नाम")},
                            singleLine=true,enabled=!busy,colors=fieldColors,shape=RoundedCornerShape(15.dp))
                        Spacer(Modifier.height(9.dp))
                    }
                    OutlinedTextField(email,{email=it.trimStart()},Modifier.fillMaxWidth(),label={Text("Email address")},
                        singleLine=true,enabled=!busy,colors=fieldColors,shape=RoundedCornerShape(15.dp))
                    Spacer(Modifier.height(9.dp))
                    OutlinedTextField(password,{password=it},Modifier.fillMaxWidth(),
                        label={Text(if(signup) "Password (कम से कम 8 अक्षर)" else "Password")},
                        singleLine=true,enabled=!busy,colors=fieldColors,
                        visualTransformation=if(reveal) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon={TextButton({reveal=!reveal}){Text(if(reveal)"Hide" else "Show",color=gold)}},
                        shape=RoundedCornerShape(15.dp))
                    if(signup) {
                        Spacer(Modifier.height(9.dp))
                        OutlinedTextField(confirm,{confirm=it},Modifier.fillMaxWidth(),label={Text("Confirm Password")},
                            singleLine=true,enabled=!busy,colors=fieldColors,
                            visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            shape=RoundedCornerShape(15.dp))
                    } else {
                        TextButton(enabled=!busy && email.contains("@"),onClick={
                            busy=true; scope.launch { try {
                                NativeSupabase.sendPasswordRecovery(email.trim()); step="recovery_otp"; otp=""
                                message="अगर इस Email पर अकाउंट है, तो 6 अंकों का OTP भेजा गया है।"
                            } catch(e:Exception){message=e.message ?: "Password reset OTP नहीं भेजा जा सका।"} finally{busy=false} }
                        },modifier=Modifier.align(Alignment.End)){Text("Forgot Password?",color=gold)}
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(onClick={
                        busy=true; message=""
                        scope.launch { try {
                            if(signup) {
                                val result=NativeSupabase.signUp(email.trim(),password,referrerId,fullName=name.trim())
                                if(result.optString("access_token").isNotBlank()) message="Supabase में Email confirmation और 6-digit OTP template चालू करें।"
                                else {step="signup_otp";otp="";message="OTP आपके Email पर भेज दिया गया है।"}
                            } else onSignedIn(NativeSupabase.signIn(context,email.trim(),password))
                        } catch(e:Exception){message=e.message ?: "Authentication पूरी नहीं हुई।"} finally{busy=false} }
                    },enabled=!busy && email.contains("@") && if(signup) name.isNotBlank() && password.length>=8 && password==confirm else password.isNotEmpty(),
                        modifier=Modifier.fillMaxWidth().height(54.dp),shape=RoundedCornerShape(16.dp),
                        colors=ButtonDefaults.buttonColors(containerColor=gold,contentColor=androidx.compose.ui.graphics.Color(0xFF24152F)),
                        elevation=ButtonDefaults.buttonElevation(defaultElevation=10.dp,pressedElevation=2.dp)) {
                        Text(if(busy)"कृपया प्रतीक्षा करें…" else if(signup)"✦  Create Account" else "✦  Login",
                            fontWeight=androidx.compose.ui.text.font.FontWeight.ExtraBold,fontSize=16.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                } else {
                    Text(if(step=="signup_otp")"Email OTP सत्यापित करें" else "Password Reset OTP",color=ink,style=MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    Text("6 अंकों का कोड $email पर भेजा गया है।",color=androidx.compose.ui.graphics.Color(0xFFC9BCEB))
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(otp,{otp=it.filter(Char::isDigit).take(6)},Modifier.fillMaxWidth(),
                        label={Text("6-digit OTP")},singleLine=true,enabled=!busy,colors=fieldColors,shape=RoundedCornerShape(15.dp))
                    Spacer(Modifier.height(12.dp))
                    Button(enabled=!busy && otp.length==6,modifier=Modifier.fillMaxWidth().height(52.dp),
                        colors=ButtonDefaults.buttonColors(containerColor=gold,contentColor=androidx.compose.ui.graphics.Color(0xFF24152F)),
                        onClick={busy=true;scope.launch{try{
                            if(step=="signup_otp"){NativeSupabase.verifyEmailOtp(context,email,otp,"signup");password="";confirm="";signup=false;step="form";otp="";message="Email सत्यापित हो गया। अब Password से Login करें।"}
                            else {recovery=NativeSupabase.verifyEmailOtp(context,email,otp,"recovery",persistSession=true);step="recovery_password"}
                        }catch(e:Exception){message=e.message ?: "OTP सत्यापित नहीं हुआ।"}finally{busy=false}}}){Text("Verify OTP")}
                    TextButton(enabled=!busy,onClick={busy=true;scope.launch{try{
                        if(step=="signup_otp")NativeSupabase.sendSignupOtp(email) else NativeSupabase.sendPasswordRecovery(email)
                        message="नया OTP भेज दिया गया है।"
                    }catch(e:Exception){message=e.message ?: "OTP दोबारा नहीं भेजा जा सका।"}finally{busy=false}}}){Text("Resend OTP",color=gold)}
                    TextButton(enabled=!busy,onClick={step="form";otp="";message=""}){Text("← वापस जाएँ",color=ink)}
                }
                if(message.isNotBlank()){Spacer(Modifier.height(10.dp));Text(message,color=if(message.contains("नहीं"))pink else gold)}
            }
            if(step=="form") {
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f),color=androidx.compose.ui.graphics.Color(0xFF8C704A))
                    Text("  OR  ",color=androidx.compose.ui.graphics.Color(0xFFFFDFA0),fontSize=12.sp,
                        fontWeight=androidx.compose.ui.text.font.FontWeight.Bold)
                    HorizontalDivider(Modifier.weight(1f),color=androidx.compose.ui.graphics.Color(0xFF8C704A))
                }
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.fillMaxWidth()
                        .background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(androidx.compose.ui.graphics.Color(0xCC4B371F),
                                    androidx.compose.ui.graphics.Color(0xCC17162E))
                            ), RoundedCornerShape(22.dp)
                        )
                        .padding(10.dp),
                    horizontalAlignment=Alignment.CenterHorizontally
                ) {
                    Text("SECURE GOOGLE SIGN-IN", color=gold, fontSize=10.sp,
                        fontWeight=androidx.compose.ui.text.font.FontWeight.ExtraBold,
                        letterSpacing=1.3.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onGoogleSignIn,enabled=!busy,
                        modifier=Modifier.fillMaxWidth().height(56.dp)
                            .graphicsLayer(shadowElevation=18f,shape=RoundedCornerShape(18.dp),clip=false),
                        shape=RoundedCornerShape(18.dp),
                        border=androidx.compose.foundation.BorderStroke(1.8.dp,gold),
                        colors=ButtonDefaults.outlinedButtonColors(
                            containerColor=androidx.compose.ui.graphics.Color(0xFFFFFBF3),
                            contentColor=androidx.compose.ui.graphics.Color(0xFF21172E)
                        )
                    ) {
                        Text("Continue with Google",fontWeight=androidx.compose.ui.text.font.FontWeight.ExtraBold,
                            fontSize=15.sp)
                    }
                }
            }
            if(!referrerId.isNullOrBlank() && step=="form") Text("आपको New Star invite link से आमंत्रित किया गया है।",color=androidx.compose.ui.graphics.Color(0xFFC9BCEB))
            Spacer(Modifier.height(12.dp))
            Text("NEW STAR  •  CREATE YOUR MOMENT",color=androidx.compose.ui.graphics.Color(0xFF9589B4),fontSize=10.sp)
        }
    }
}

@Composable
fun NativePasswordRecoveryScreen(
    session: NativeSession,
    onPasswordSaved: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("New Star", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(12.dp))
        Text("नया Password सेट करें", style = MaterialTheme.typography.titleLarge)
        Text("Password सेट होने के बाद आप Google या Email + Password, दोनों से Login कर सकेंगे।")
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            modifier = Modifier.fillMaxWidth(), label = { Text("New Password") },
            singleLine = true, enabled = !busy,
        
    colors = newStarTextFieldColors(),)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = confirm, onValueChange = { confirm = it },
            modifier = Modifier.fillMaxWidth(), label = { Text("Confirm Password") },
            singleLine = true, enabled = !busy,
        
    colors = newStarTextFieldColors(),)
        Spacer(Modifier.height(12.dp))
        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy && password.length >= 8 && password == confirm,
            onClick = {
                busy = true
                message = ""
                scope.launch {
                    try {
                        NativeSupabase.updateAuthUser(JSONObject().put("password", password), session)
                        onPasswordSaved()
                    } catch (e: Exception) {
                        message = e.message ?: "Password अपडेट नहीं हुआ।"
                    } finally { busy = false }
                }
            }
        ) { Text(if (busy) "सेव हो रहा है…" else "Save Password") }
        if (message.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(message, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
fun NativeProfileScreen(
    session: NativeSession?,
    onLogout: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    onOpenMonetization: () -> Unit,
    onNavigate: (String) -> Unit,
    onOpenVideo: (String) -> Unit,
    onOpenLogin: () -> Unit
) {
    if (session == null) {
        var showLoginMenu by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(120.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(40.dp)) {
                    Text("←", color = androidx.compose.ui.graphics.Color.White, fontSize = 24.sp)
                }
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    IconButton(onClick = { showLoginMenu = true }, modifier = Modifier.size(40.dp)) {
                        Text("⋮")
                    }
                    DropdownMenu(expanded = showLoginMenu, onDismissRequest = { showLoginMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Login / Sign Up") },
                            onClick = { showLoginMenu = false; onOpenLogin() }
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(92.dp).clip(RoundedCornerShape(28.dp))
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(androidx.compose.ui.graphics.Color(0xFFFFD98B), androidx.compose.ui.graphics.Color(0xFFFF78B7))
                        )).padding(2.dp)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(androidx.compose.ui.graphics.Color(0xFF33205A), androidx.compose.ui.graphics.Color(0xFF101B3A))
                        ), RoundedCornerShape(26.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { viewContext ->
                            android.widget.ImageView(viewContext).apply {
                                setImageResource(R.mipmap.ic_launcher)
                                scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                                contentDescription = "New Star app icon"
                            }
                        },
                        modifier = Modifier.fillMaxSize().padding(5.dp)
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text("Welcome to New Star", style = MaterialTheme.typography.titleLarge,
                        fontWeight=androidx.compose.ui.text.font.FontWeight.ExtraBold)
                    Text("Create your profile, connect with creators and shine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp).padding(top=16.dp),
                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Button(onClick=onOpenLogin,modifier=Modifier.weight(1f)) { Text("Login") }
                OutlinedButton(onClick=onOpenLogin,modifier=Modifier.weight(1f)) { Text("Sign Up") }
            }
        }
        return
    }
    NativeAuthenticatedProfileScreen(
        session = session,
        onLogout = onLogout,
        onOpenSettings = onOpenSettings,
        onBack = onBack,
        onOpenMonetization = onOpenMonetization,
        onNavigate = onNavigate,
        onOpenVideo = onOpenVideo
    )
}

@Composable
private fun NativeProfileOverflowMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMonetization: () -> Unit,
    onNavigate: (String) -> Unit,
    onLogout: () -> Unit
) {
    Box {
        IconButton(onClick = { onExpandedChange(true) }, modifier = Modifier.size(40.dp)) { Text("⋮") }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            DropdownMenuItem(text = { Text("Main Settings") }, leadingIcon = { Text("⚙") },
                onClick = { onExpandedChange(false); onOpenSettings() })
            DropdownMenuItem(text = { Text("Upload") }, leadingIcon = { Text("＋") },
                onClick = { onExpandedChange(false); onNavigate("Upload") })
            DropdownMenuItem(text = { Text("Wallet") }, leadingIcon = { Text("◉") },
                onClick = { onExpandedChange(false); onNavigate("Wallet") })
            DropdownMenuItem(text = { Text("Inbox") }, leadingIcon = { Text("✉") },
                onClick = { onExpandedChange(false); onNavigate("Inbox") })
            DropdownMenuItem(text = { Text("Monetization") }, leadingIcon = { Text("₹") },
                onClick = { onExpandedChange(false); onOpenMonetization() })
            DropdownMenuItem(text = { Text("LIVE") }, leadingIcon = { Text("●") },
                onClick = { onExpandedChange(false); onNavigate("Live") })
            DropdownMenuItem(text = { Text("Gaming") }, leadingIcon = { Text("🎮") },
                onClick = { onExpandedChange(false); onNavigate("Gaming") })
            DropdownMenuItem(text = { Text("Logout") }, leadingIcon = { Text("↪") },
                onClick = { onExpandedChange(false); onLogout() })
        }
    }
}

@Composable
@androidx.compose.runtime.NonRestartableComposable
private fun NativeAuthenticatedProfileScreen(
    session: NativeSession,
    onLogout: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    onOpenMonetization: () -> Unit,
    onNavigate: (String) -> Unit,
    onOpenVideo: (String) -> Unit
) {
    val context = LocalContext.current
    var profile by remember { mutableStateOf<JSONObject?>(null) }
    var videos by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var avatarUrl by remember { mutableStateOf("") }
    var coverUrl by remember { mutableStateOf("") }
    var coverX by remember { mutableFloatStateOf(0f) }
    var coverY by remember { mutableFloatStateOf(0f) }
    var coverScale by remember { mutableFloatStateOf(1f) }
    var avatarX by remember { mutableFloatStateOf(0f) }
    var avatarY by remember { mutableFloatStateOf(0f) }
    var avatarScale by remember { mutableFloatStateOf(1f) }
    var coverPreviewSize by remember { mutableStateOf(IntSize.Zero) }
    var coverSaveBusy by remember { mutableStateOf(false) }
    var showAvatarPreview by remember { mutableStateOf(false) }
    var showMainMenu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var photoBusy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    BackHandler(enabled = editing) { editing = false }
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }
    var locationVisibility by remember { mutableStateOf("hidden") }
    var locationQuery by remember { mutableStateOf("") }
    var locationResults by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var selectedLocation by remember { mutableStateOf<JSONObject?>(null) }
    var locationSearching by remember { mutableStateOf(false) }
    var socialLinks by remember { mutableStateOf(mapOf(
        "website" to "", "facebook" to "", "instagram" to "", "youtube" to "",
        "tiktok" to "", "whatsapp" to "", "phone" to ""
    )) }
    var refresh by remember { mutableIntStateOf(0) }
    var followerCount by remember { mutableIntStateOf(0) }
    var followingCount by remember { mutableIntStateOf(0) }
    var videoTab by remember { mutableStateOf("All Videos") }
    val filteredVideos = remember(videos, videoTab) {
        videos.filter { row ->
            when (videoTab) {
                "Short Videos" -> row.optString("video_type").equals("short", true)
                "Long Videos" -> row.optString("video_type").equals("long", true)
                else -> true
            }
        }
    }
    val scope = rememberCoroutineScope()
    val videoManager: NativeProfileVideoManagementViewModel =
        viewModel(key = "profile-video-management-${session.userId}")
    val videoManagerState = videoManager.uiState
    var selectedVideoForManagement by remember { mutableStateOf<JSONObject?>(null) }
    var editVideoTitle by remember { mutableStateOf("") }
    var editVideoTags by remember { mutableStateOf("") }
    var editVideoVisibility by remember { mutableStateOf("public") }
    var confirmVideoDelete by remember { mutableStateOf(false) }
    var videoManagerNotice by remember { mutableStateOf("") }
    var audioMixVideo by remember { mutableStateOf<JSONObject?>(null) }
    var giftHistoryOpen by remember { mutableStateOf(false) }
    var giftHistoryLoading by remember { mutableStateOf(false) }
    var giftHistoryError by remember { mutableStateOf("") }
    var giftHistoryRows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var giftSenderNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }


    LaunchedEffect(videoManagerState.updatedVideo, videoManagerState.deletedVideoId, videoManagerState.message) {
        val updated = videoManagerState.updatedVideo
        if (updated != null) {
            val updatedId = updated.optString("id")
            videos = videos.map { current ->
                if (current.optString("id") == updatedId) updated else current
            }
            videoManagerNotice = videoManagerState.message.orEmpty()
            selectedVideoForManagement = null
            videoManager.clearFeedback()
        }
        val deletedId = videoManagerState.deletedVideoId
        if (!deletedId.isNullOrBlank()) {
            videos = videos.filterNot { it.optString("id") == deletedId }
            videoManagerNotice = videoManagerState.message.orEmpty()
            selectedVideoForManagement = null
            confirmVideoDelete = false
            videoManager.clearFeedback()
        }
    }


    LaunchedEffect(giftHistoryOpen, session.userId) {
        if (!giftHistoryOpen) return@LaunchedEffect
        giftHistoryLoading = true
        giftHistoryError = ""
        try {
            val rows = NativeSupabase.get(
                "/rest/v1/creator_gift_earnings?select=id,sender_id,gift_name,coins,gross_coins,created_at,source_type,video_id&creator_id=eq.${Uri.encode(session.userId)}&order=created_at.desc&limit=200",
                session
            )
            giftHistoryRows = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            val senderIds = giftHistoryRows.map { it.optString("sender_id") }
                .filter { it.isNotBlank() && it != "null" }.distinct()
            giftSenderNames = if (senderIds.isEmpty()) emptyMap() else {
                val filter = Uri.encode("(${senderIds.joinToString(",")})")
                val profiles = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name&user_id=in.$filter",
                    session
                )
                (0 until profiles.length()).mapNotNull { profiles.optJSONObject(it) }
                    .associate { row ->
                        row.optString("user_id") to row.optString("full_name")
                            .ifBlank { "@${row.optString("username")}" }
                    }
            }
        } catch (e: Exception) {
            giftHistoryRows = emptyList()
            giftHistoryError = e.message ?: "Gift history लोड नहीं हुई।"
        } finally {
            giftHistoryLoading = false
        }
    }

    LaunchedEffect(locationQuery) {
        val query = locationQuery.trim()
        if (query.length < 2) {
            locationResults = emptyList()
            locationSearching = false
        } else {
            kotlinx.coroutines.delay(350)
            locationSearching = true
            try {
                val result = NativeSupabase.invokeFunction(
                    "mapbox-geocode",
                    JSONObject().put("query", query).put("scope", "creator"),
                    session
                )
                val features = result.optJSONArray("features") ?: JSONArray()
                locationResults = (0 until features.length()).mapNotNull { features.optJSONObject(it) }
                if (locationQuery.trim() == query && locationResults.isEmpty()) error = "इस नाम से कोई शहर या इलाका नहीं मिला।"
            } catch (e: Exception) {
                if (locationQuery.trim() == query) error = e.message ?: "Location search नहीं चला।"
                locationResults = emptyList()
            } finally {
                if (locationQuery.trim() == query) locationSearching = false
            }
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            photoBusy = true
            error = ""
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Avatar फोटो पढ़ नहीं सकी।")
                require(bytes.size in 1..(5 * 1024 * 1024)) { "Avatar फोटो 5 MB से छोटी होनी चाहिए।" }
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                require(mime.startsWith("image/")) { "कृपया image file चुनें।" }
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.lowercase() ?: "jpg"
                val path = "${session.userId}/avatar_${System.currentTimeMillis()}.$ext"
                val url = NativeSupabase.uploadPublicObject("avatars", path, bytes, mime, session)
                val user = NativeSupabase.currentUser(session)
                val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
                metadata.put("avatar_url", url)
                NativeSupabase.updateUserMetadata(metadata, session)
                NativeSupabase.patch("/rest/v1/profiles?user_id=eq.${Uri.encode(session.userId)}",
                    JSONObject().put("avatar_url", url), session)
                avatarUrl = url
                refresh++
            } catch (e: Exception) { error = e.message ?: "Avatar upload असफल हुआ।" }
            finally { photoBusy = false }
        }
    }


    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            photoBusy = true
            error = ""
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Cover फोटो पढ़ नहीं सकी।")
                require(bytes.size in 1..(8 * 1024 * 1024)) { "Cover फोटो 8 MB से छोटी होनी चाहिए।" }
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                require(mime.startsWith("image/")) { "कृपया image file चुनें।" }
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.lowercase() ?: "jpg"
                val path = "${session.userId}/cover_${System.currentTimeMillis()}.$ext"
                val url = NativeSupabase.uploadPublicObject("avatars", path, bytes, mime, session)
                val user = NativeSupabase.currentUser(session)
                val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
                metadata.put("cover_url", url)
                metadata.put("cover_transform", JSONObject().put("x", coverX).put("y", coverY).put("scale", coverScale))
                NativeSupabase.updateUserMetadata(metadata, session)
                NativeSupabase.upsert(
                    "/rest/v1/creator_profile_extras",
                    JSONObject().put("user_id", session.userId)
                        .put("cover_url", url)
                        .put("cover_transform", metadata.optJSONObject("cover_transform") ?: JSONObject()),
                    session
                )
                coverUrl = url
            } catch (e: Exception) { error = e.message ?: "Cover upload असफल हुआ।" }
            finally { photoBusy = false }
        }
    }

    LaunchedEffect(session.userId, refresh) {
        loading = true; error = ""
        try {
            NativeSupabase.ensureCreatorProfile(session)
            val id = Uri.encode(session.userId)
            val rows = NativeSupabase.get("/rest/v1/profiles?select=user_id,username,full_name,avatar_url,bio,is_private,creator_location_visibility,creator_location_name,creator_location_latitude,creator_location_longitude,creator_mapbox_place_id&user_id=eq.$id", session)
            profile = rows.optJSONObject(0)
            fullName = profile?.optString("full_name").orEmpty()
            username = profile?.optString("username").orEmpty()
            bio = profile?.optString("bio").orEmpty()
            avatarUrl = profile?.optString("avatar_url").orEmpty()
            isPrivate = profile?.optBoolean("is_private") ?: false
            locationVisibility = profile?.optString("creator_location_visibility").takeUnless { it.isNullOrBlank() || it == "null" } ?: "hidden"
            locationQuery = profile?.optString("creator_location_name").orEmpty()
            selectedLocation = if (locationQuery.isNotBlank()) {
                // org.json rejects NaN/Infinity in put(); older profiles may have a
                // location name without saved coordinates. Keep those fields absent.
                val location = JSONObject()
                    .put("id", profile?.optString("creator_mapbox_place_id").orEmpty())
                    .put("name", locationQuery)
                val latitude = profile?.takeIf { !it.isNull("creator_location_latitude") }
                    ?.optDouble("creator_location_latitude")
                val longitude = profile?.takeIf { !it.isNull("creator_location_longitude") }
                    ?.optDouble("creator_location_longitude")
                if (latitude != null && latitude.isFinite()) location.put("latitude", latitude)
                if (longitude != null && longitude.isFinite()) location.put("longitude", longitude)
                location
            } else null
            val user = NativeSupabase.currentUser(session)
            val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
            val avatarTransform = metadata.optJSONObject("avatar_transform") ?: JSONObject()
            avatarX = avatarTransform.optDouble("x", 0.0).toFloat().coerceIn(-50f, 50f)
            avatarY = avatarTransform.optDouble("y", 0.0).toFloat().coerceIn(-50f, 50f)
            avatarScale = avatarTransform.optDouble("scale", 1.0).toFloat().coerceIn(1f, 4f)
            val extrasRows = NativeSupabase.get(
                "/rest/v1/creator_profile_extras?select=cover_url,cover_transform,website,facebook,instagram,youtube,tiktok&user_id=eq.$id",
                session
            )
            val extras = extrasRows.optJSONObject(0)
            coverUrl = extras?.optString("cover_url")?.takeIf { it.isNotBlank() && it != "null" }
                ?: metadata.optString("cover_url").orEmpty()
            val coverTransform = extras?.optJSONObject("cover_transform")
                ?: metadata.optJSONObject("cover_transform") ?: JSONObject()
            coverX = coverTransform.optDouble("x", 0.0).toFloat().coerceIn(-50f, 50f)
            coverY = coverTransform.optDouble("y", 0.0).toFloat().coerceIn(-50f, 50f)
            coverScale = coverTransform.optDouble("scale", 1.0).toFloat().coerceIn(1f, 4f)
            socialLinks = socialLinks.mapValues { (key, _) ->
                extras?.optString(key)?.takeIf { it.isNotBlank() && it != "null" }
                    ?: metadata.optString(key).takeUnless { it == "null" }.orEmpty()
            }
            val videoRows = NativeSupabase.get("/rest/v1/videos?select=id,caption,tags,visibility,video_url,thumbnail_url,category,video_type,likes_count,views_count,created_at,processing_status&user_id=eq.$id&order=created_at.desc&limit=100", session)
            videos = (0 until videoRows.length()).mapNotNull { videoRows.optJSONObject(it) }
            suspend fun countRows(path: String): Int {
                var offset = 0
                var total = 0
                while (true) {
                    val page = NativeSupabase.getRange(path, session, offset, offset + 999)
                    total += page.length()
                    if (page.length() < 1000 || offset >= 99_000) break
                    offset += 1000
                }
                return total
            }
            followerCount = countRows("/rest/v1/followers?select=follower_id&following_id=eq.$id&order=follower_id")
            followingCount = countRows("/rest/v1/followers?select=following_id&follower_id=eq.$id&order=following_id")
        } catch (e: Exception) { error = e.message ?: "Profile लोड नहीं हुई।" }
        finally { loading = false }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (loading) CircularProgressIndicator(Modifier.padding(16.dp))
        else {
            if (coverUrl.isNotBlank()) {
                Box(
                    Modifier.fillMaxWidth().height(120.dp)
                        .graphicsLayer { translationY = -8.dp.toPx() }
                        .onSizeChanged { coverPreviewSize = it }
                        .pointerInput(coverPreviewSize, editing) {
                            if (editing) detectTransformGestures { _, pan, zoom, _ ->
                                coverScale = (coverScale * zoom).coerceIn(1f, 4f)
                                if (coverPreviewSize.width > 0 && coverPreviewSize.height > 0) {
                                    coverX = (coverX + pan.x / coverPreviewSize.width * 100f).coerceIn(-50f, 50f)
                                    coverY = (coverY + pan.y / coverPreviewSize.height * 100f).coerceIn(-50f, 50f)
                                }
                            }
                        }
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(40.dp)) {
                        Text("←", color = androidx.compose.ui.graphics.Color.White, fontSize = 24.sp)
                    }
                    AsyncImage(
                        model = coverUrl, contentDescription = "Profile cover preview",
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            translationX = coverX / 100f * coverPreviewSize.width
                            translationY = coverY / 100f * coverPreviewSize.height
                            scaleX = coverScale
                            scaleY = coverScale
                        },
                        contentScale = ContentScale.Crop
                    )
                    Box(modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                        NativeProfileOverflowMenu(
                            expanded = showMainMenu,
                            onExpandedChange = { showMainMenu = it },
                            onOpenSettings = onOpenSettings,
                            onOpenMonetization = onOpenMonetization,
                            onNavigate = onNavigate,
                            onLogout = onLogout
                        )
                    }
                }
                if (editing) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !coverSaveBusy, onClick = {
                        scope.launch {
                            coverSaveBusy = true
                            error = ""
                            try {
                                val user = NativeSupabase.currentUser(session)
                                val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
                                val transform = JSONObject()
                                    .put("x", coverX.coerceIn(-50f, 50f))
                                    .put("y", coverY.coerceIn(-50f, 50f))
                                    .put("scale", coverScale.coerceIn(1f, 4f))
                                metadata.put("cover_url", coverUrl).put("cover_transform", transform)
                                NativeSupabase.updateUserMetadata(metadata, session)
                                NativeSupabase.upsert(
                                    "/rest/v1/creator_profile_extras",
                                    JSONObject().put("user_id", session.userId)
                                        .put("cover_url", coverUrl)
                                        .put("cover_transform", transform)
                                        .put("website", socialLinks["website"].orEmpty())
                                        .put("facebook", socialLinks["facebook"].orEmpty())
                                        .put("instagram", socialLinks["instagram"].orEmpty())
                                        .put("youtube", socialLinks["youtube"].orEmpty())
                                        .put("tiktok", socialLinks["tiktok"].orEmpty()),
                                    session
                                )
                            } catch (e: Exception) {
                                error = e.message ?: "Cover position सेव नहीं हुई।"
                            } finally { coverSaveBusy = false }
                        }
                    }) { Text(if (coverSaveBusy) "Saving…" else "Save cover position") }
                }
                }
            } else {
                // Keep the cover edit affordance inside the Profile header even
                // before the creator has uploaded a banner image.
                Box(
                    Modifier.fillMaxWidth().height(120.dp)
                        .graphicsLayer { translationY = -8.dp.toPx() }
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(40.dp)) {
                        Text("←", color = MaterialTheme.colorScheme.onSurface, fontSize = 24.sp)
                    }
                    Text(
                        "Add cover photo",
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                        NativeProfileOverflowMenu(
                            expanded = showMainMenu,
                            onExpandedChange = { showMainMenu = it },
                            onOpenSettings = onOpenSettings,
                            onOpenMonetization = onOpenMonetization,
                            onNavigate = onNavigate,
                            onLogout = onLogout
                        )
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            if (editing) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { editing = false }, enabled = !saving && !photoBusy) { Text("← Back") }
                    Spacer(Modifier.weight(1f))
                    Text("Edit profile", style = MaterialTheme.typography.titleMedium)
                }
            }
            // Keep the avatar and identity block entirely below the cover banner.
            Box(
                Modifier.padding(top = 24.dp).size(84.dp)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = "Profile photo — tap to enlarge",
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                            .pointerInput(editing, avatarScale) {
                                if (editing) detectTransformGestures { _, pan, zoom, _ ->
                                    avatarScale = (avatarScale * zoom).coerceIn(1f, 4f)
                                    avatarX = (avatarX + pan.x / size.width.coerceAtLeast(1) * 100f).coerceIn(-50f, 50f)
                                    avatarY = (avatarY + pan.y / size.height.coerceAtLeast(1) * 100f).coerceIn(-50f, 50f)
                                }
                            }
                            .graphicsLayer {
                                translationX = avatarX / 100f * size.width
                                translationY = avatarY / 100f * size.height
                                scaleX = avatarScale
                                scaleY = avatarScale
                            }
                            .clickable { showAvatarPreview = true },
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text("●", style = MaterialTheme.typography.headlineMedium)
                }
                IconButton(
                    onClick = { editing = true },
                    modifier = Modifier.align(Alignment.BottomEnd).size(30.dp)
                ) { Text("✎") }
            }
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    fullName.ifBlank { username.ifBlank { session.email } },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "@${username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (editing) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !photoBusy, onClick = { avatarPicker.launch(arrayOf("image/*")) }) {
                        Text(if (photoBusy) "Uploading…" else "✎ Profile photo")
                    }
                    OutlinedButton(enabled = !photoBusy, onClick = { coverPicker.launch(arrayOf("image/*")) }) {
                        Text("✎ Cover photo")
                    }
                }
                OutlinedTextField(fullName, { fullName = it }, Modifier.fillMaxWidth(), label = { Text("Display name") }, singleLine = true,
    colors = newStarTextFieldColors(),)
                OutlinedTextField(username, { username = it.trim().replace(" ", "") }, Modifier.fillMaxWidth(), label = { Text("Username") }, singleLine = true,
    colors = newStarTextFieldColors(),)
                OutlinedTextField(bio, { bio = it }, Modifier.fillMaxWidth(), label = { Text("Bio") }, minLines = 3,
    colors = newStarTextFieldColors(),)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Private account", style = MaterialTheme.typography.titleSmall)
                        Text("केवल approved followers आपकी private videos देख पाएँगे।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                }
                Text("Creator location", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = locationQuery,
                    onValueChange = { locationQuery = it; selectedLocation = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("City, area or country") },
                    singleLine = true,
                    trailingIcon = {
                        if (locationQuery.isNotBlank()) TextButton(onClick = {
                            locationQuery = ""; selectedLocation = null; locationResults = emptyList()
                        }) { Text("Clear") }
                    },
                
    colors = newStarTextFieldColors(),)
                if (locationSearching) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("दुनिया भर में जगह खोज रहे हैं…", Modifier.padding(start = 8.dp))
                    }
                }
                if (locationResults.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 190.dp)) {
                        locationResults.forEach { feature ->
                            val center = feature.optJSONArray("center")
                            val valid = center != null && center.length() >= 2 &&
                                center.optDouble(0, Double.NaN).isFinite() &&
                                center.optDouble(1, Double.NaN).isFinite()
                            if (valid) TextButton(
                                onClick = {
                                    selectedLocation = JSONObject()
                                        .put("id", feature.optString("id"))
                                        .put("name", feature.optString("name").take(240))
                                        .put("longitude", center!!.optDouble(0))
                                        .put("latitude", center!!.optDouble(1))
                                    locationQuery = feature.optString("name").take(240)
                                    locationResults = emptyList()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(feature.optString("name"), Modifier.fillMaxWidth()) }
                        }
                    }
                }
                Text(
                    selectedLocation?.optString("name")?.let { "✓ Selected: $it" }
                        ?: "नतीजे में से शहर/इलाका चुनें। घर का पता न डालें।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Creator location visibility", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = locationVisibility == "hidden",
                        onClick = { locationVisibility = "hidden" }, label = { Text("Hidden") })
                    FilterChip(selected = locationVisibility == "public",
                        onClick = { locationVisibility = "public" }, label = { Text("Public") })
                }
                Text("Social links", style = MaterialTheme.typography.titleSmall)
                listOf("website" to "Website", "facebook" to "Facebook",
                    "instagram" to "Instagram", "youtube" to "YouTube",
                    "tiktok" to "TikTok", "whatsapp" to "WhatsApp", "phone" to "Phone"
                ).forEach { (key, label) ->
                    OutlinedTextField(
                        value = socialLinks[key].orEmpty(),
                        onValueChange = { value -> socialLinks = socialLinks.toMutableMap().apply { put(key, value) } },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(label) },
                        singleLine = true,
                    
    colors = newStarTextFieldColors(),)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !saving && username.matches(Regex("[A-Za-z0-9_.]{3,30}")), onClick = {
                        saving = true; error = ""
                        scope.launch {
                            try {
                                val id = Uri.encode(session.userId)
                                val cleanName = fullName.trim()
                                val cleanUsername = username.trim()
                                val cleanBio = bio.trim()
                                val user = NativeSupabase.currentUser(session)
                                val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
                                metadata.put("avatar_transform", JSONObject()
                                    .put("x", avatarX.coerceIn(-50f, 50f))
                                    .put("y", avatarY.coerceIn(-50f, 50f))
                                    .put("scale", avatarScale.coerceIn(1f, 4f)))
                                metadata.put("full_name", cleanName)
                                    .put("username", cleanUsername)
                                    .put("bio", cleanBio)
                                socialLinks.forEach { (key, value) -> metadata.put(key, value.trim()) }
                                NativeSupabase.updateUserMetadata(metadata, session)
                                NativeSupabase.upsert(
                                    "/rest/v1/creator_profile_extras",
                                    JSONObject().put("user_id", session.userId)
                                        .put("cover_url", coverUrl.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                                        .put("cover_transform", JSONObject()
                                            .put("x", coverX).put("y", coverY).put("scale", coverScale))
                                        .put("website", socialLinks["website"].orEmpty().trim())
                                        .put("facebook", socialLinks["facebook"].orEmpty().trim())
                                        .put("instagram", socialLinks["instagram"].orEmpty().trim())
                                        .put("youtube", socialLinks["youtube"].orEmpty().trim())
                                        .put("tiktok", socialLinks["tiktok"].orEmpty().trim()),
                                    session
                                )
                                NativeSupabase.patch("/rest/v1/profiles?user_id=eq.$id",
                                    JSONObject().put("full_name", cleanName)
                                        .put("username", cleanUsername)
                                        .put("bio", cleanBio)
                                        .put("is_private", isPrivate)
                                        .put("creator_location_visibility", locationVisibility)
                                        .put("creator_location_name", selectedLocation?.optString("name") ?: JSONObject.NULL)
                                        .put("creator_location_latitude", selectedLocation?.optDouble("latitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
                                        .put("creator_location_longitude", selectedLocation?.optDouble("longitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
                                        .put("creator_mapbox_place_id", selectedLocation?.optString("id") ?: JSONObject.NULL), session)
                                profile = (profile ?: JSONObject()).put("full_name", cleanName)
                                    .put("username", cleanUsername).put("bio", cleanBio)
                                    .put("is_private", isPrivate)
                                    .put("creator_location_visibility", locationVisibility)
                                    .put("creator_location_name", selectedLocation?.optString("name") ?: JSONObject.NULL)
                                    .put("creator_location_latitude", selectedLocation?.optDouble("latitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
                                    .put("creator_location_longitude", selectedLocation?.optDouble("longitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
                                    .put("creator_mapbox_place_id", selectedLocation?.optString("id") ?: JSONObject.NULL)
                                editing = false
                                refresh++
                            } catch (e: Exception) { error = e.message ?: "Profile save नहीं हुई।" }
                            finally { saving = false }
                        }
                    }) { Text(if (saving) "Saving…" else "Save profile") }
                    TextButton(enabled = !saving, onClick = {
                        fullName = profile?.optString("full_name").orEmpty()
                        username = profile?.optString("username").orEmpty()
                        bio = profile?.optString("bio").orEmpty()
                        isPrivate = profile?.optBoolean("is_private") ?: false
                        locationVisibility = profile?.optString("creator_location_visibility")
                            .takeUnless { it.isNullOrBlank() || it == "null" } ?: "hidden"
                        locationQuery = profile?.optString("creator_location_name").orEmpty()
                        selectedLocation = if (locationQuery.isNotBlank()) JSONObject()
                            .put("id", profile?.optString("creator_mapbox_place_id").orEmpty())
                            .put("name", locationQuery)
                            .put("latitude", profile?.optDouble("creator_location_latitude") ?: Double.NaN)
                            .put("longitude", profile?.optDouble("creator_location_longitude") ?: Double.NaN)
                            else null
                        editing = false
                    }) { Text("Cancel") }
                }
                Text("Username में 3–30 अक्षर: English letters, numbers, _ या .")
            } else {
                Text(bio)

            }
            TextButton(onClick = { giftHistoryOpen = true }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
                Text("🎁 Gifts received · Gift history")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(videos.size.toString(), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Text("Videos", style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(followerCount.toString(), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Text("Followers", style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(followingCount.toString(), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Text("Following", style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                listOf("All Videos", "Short Videos", "Long Videos").forEach { tab ->
                    Column(Modifier.weight(1f).clickable { videoTab = tab }.padding(vertical = 9.dp),
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Text(tab, maxLines = 1, style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (videoTab == tab) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                            color = if (videoTab == tab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(5.dp))
                        Divider(Modifier.fillMaxWidth().height(2.dp),
                            color = if (videoTab == tab) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            if (videoManagerNotice.isNotBlank()) Text(videoManagerNotice, color = MaterialTheme.colorScheme.primary)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filteredVideos.chunked(3).forEach { videoRow ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        videoRow.forEach { item ->
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val providerId = item.optString("provider_video_id").ifBlank {
                                    item.optString("video_url").takeIf { it.startsWith("cloudflare://") }
                                        ?.removePrefix("cloudflare://").orEmpty()
                                }
                                val thumb = item.optString("thumbnail_url").takeIf { it.startsWith("https://") }
                                    ?: providerId.takeIf { it.isNotBlank() }?.let {
                                        "https://videodelivery.net/$it/thumbnails/thumbnail.jpg?time=1s&width=640"
                                    }.orEmpty()
                                Box(Modifier.fillMaxWidth().aspectRatio(
                                    if (item.optString("video_type").equals("short", true)) 9f / 16f else 16f / 9f
                                ).clip(RoundedCornerShape(8.dp)).clickable {
                                    item.optString("id").takeIf { it.isNotBlank() }?.let(onOpenVideo)
                                }) {
                                    if (thumb.isNotBlank()) {
                                        AsyncImage(model = thumb, contentDescription = item.optString("caption"),
                                            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    } else {
                                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
                                            Box(contentAlignment = Alignment.Center) { Text("▶") }
                                        }
                                    }
                                }
                                Text(item.optString("caption").ifBlank { "Untitled video" },
                                    maxLines = 1, style = MaterialTheme.typography.labelSmall)
                                TextButton(
                                    enabled = !videoManagerState.busy,
                                    onClick = {
                                        selectedVideoForManagement = item
                                        confirmVideoDelete = false
                                        editVideoTitle = item.optString("caption")
                                        val currentTags = item.optJSONArray("tags") ?: JSONArray()
                                        editVideoTags = (0 until currentTags.length()).joinToString(", ") { currentTags.optString(it) }
                                        editVideoVisibility = item.optString("visibility")
                                            .takeIf { it in setOf("public", "unlisted", "private") } ?: "public"
                                        videoManager.clearFeedback()
                                    },
                                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                                ) { Text("⋮", style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                        repeat(3 - videoRow.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (filteredVideos.isEmpty()) Text("इस श्रेणी में अभी कोई वीडियो नहीं है।")
            }
            }
        }
    }


    if (giftHistoryOpen) {
        AlertDialog(
            onDismissRequest = { if (!giftHistoryLoading) giftHistoryOpen = false },
            title = { Text("Gift received history") },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    when {
                        giftHistoryLoading -> CircularProgressIndicator()
                        giftHistoryError.isNotBlank() -> Text(giftHistoryError, color = MaterialTheme.colorScheme.error)
                        giftHistoryRows.isEmpty() -> Text("अभी तक कोई Gift प्राप्त नहीं हुआ है।")
                        else -> {
                            Text("किसने कौन-सा Gift और कितने Coins भेजे")
                            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                                items(giftHistoryRows, key = { it.optString("id") }) { row ->
                                    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                        val senderId = row.optString("sender_id")
                                        Text(giftSenderNames[senderId] ?: "Creator ${senderId.take(8)}",
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                                        Text("${row.optString("gift_name")} · ${row.optLong("coins")} coins")
                                        Text(row.optString("created_at"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { giftHistoryOpen = false }) { Text("Close") }
            }
        )
    }
    if (showAvatarPreview && avatarUrl.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { showAvatarPreview = false },
            confirmButton = { TextButton(onClick = { showAvatarPreview = false }) { Text("Close") } },
            text = {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = "Expanded profile photo",
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
        )
    }

    selectedVideoForManagement?.let { selected ->
        AlertDialog(
            onDismissRequest = {
                if (!videoManagerState.busy) {
                    selectedVideoForManagement = null
                    confirmVideoDelete = false
                }
            },
            title = { Text("Video settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editVideoTitle,
                        onValueChange = { editVideoTitle = it.take(2000) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Title / Caption") },
                        minLines = 2,
                        maxLines = 4,
                        enabled = !videoManagerState.busy,
                    
    colors = newStarTextFieldColors(),)
                    OutlinedTextField(
                        value = editVideoTags,
                        onValueChange = { editVideoTags = it.take(1000) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Hashtags (comma separated)") },
                        supportingText = { Text("अधिकतम 30 hashtags; # अपने आप जोड़ा जाएगा।") },
                        enabled = !videoManagerState.busy,
                    
    colors = newStarTextFieldColors(),)
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !videoManagerState.busy,
                        onClick = {
                            audioMixVideo = JSONObject(selected.toString())
                            selectedVideoForManagement = null
                            confirmVideoDelete = false
                        }
                    ) { Text("🎙️ Voice / Music Mix") }
                    Text("Video privacy", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("public" to "Public", "unlisted" to "Unlisted", "private" to "Private").forEach { option ->
                            FilterChip(
                                selected = editVideoVisibility == option.first,
                                onClick = { editVideoVisibility = option.first },
                                enabled = !videoManagerState.busy,
                                label = { Text(option.second) }
                            )
                        }
                    }
                    videoManagerState.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    if (videoManagerState.busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Saving…")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !videoManagerState.busy,
                    onClick = {
                        videoManager.update(
                            session,
                            selected.optString("id"),
                            editVideoTitle,
                            editVideoTags,
                            editVideoVisibility
                        )
                    }
                ) { Text("Save details") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        enabled = !videoManagerState.busy,
                        onClick = { confirmVideoDelete = true }
                    ) { Text("Delete video") }
                    TextButton(
                        enabled = !videoManagerState.busy,
                        onClick = {
                            selectedVideoForManagement = null
                            confirmVideoDelete = false
                        }
                    ) { Text("Cancel") }
                }
            }
        )
    }

    audioMixVideo?.let { mixVideo ->
        NativeProfileVideoAudioMixerDialog(
            session = session,
            video = mixVideo,
            onDismiss = { audioMixVideo = null },
            onSaved = { changed ->
                val changedId = changed.optString("id")
                videos = videos.map { existing ->
                    if (existing.optString("id") == changedId) changed else existing
                }
                audioMixVideo = null
                videoManagerNotice = "Audio mix सेव हो गया।"
                refresh++
            }
        )
    }

    if (confirmVideoDelete) {
        AlertDialog(
            onDismissRequest = { if (!videoManagerState.busy) confirmVideoDelete = false },
            title = { Text("Delete this video?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("यह वीडियो आपके profile और feed से हट जाएगा। यह कार्रवाई वापस नहीं की जा सकती।")
                    videoManagerState.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    if (videoManagerState.busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Deleting video…")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !videoManagerState.busy,
                    onClick = {
                        val selected = selectedVideoForManagement ?: return@TextButton
                        videoManager.delete(session, selected)
                    }
                ) { Text(if (videoManagerState.busy) "Deleting…" else "Delete permanently") }
            },
            dismissButton = {
                TextButton(
                    enabled = !videoManagerState.busy,
                    onClick = { confirmVideoDelete = false }
                ) { Text("Keep video") }
            }
        )
    }
}

@Composable
fun NativeInboxScreen(session: NativeSession, initialPeer: String? = null) {
    val context = LocalContext.current
    var messages by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var peer by remember(initialPeer) { mutableStateOf(initialPeer.orEmpty()) }
    var peerSearch by remember { mutableStateOf("") }
    var creatorResults by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var peerProfiles by remember { mutableStateOf<Map<String, JSONObject>>(emptyMap()) }
    var followRequests by remember(session.userId) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var followRequestProfiles by remember(session.userId) { mutableStateOf<Map<String, JSONObject>>(emptyMap()) }
    var followRequestsLoading by remember(session.userId) { mutableStateOf(true) }
    var requestActionIds by remember(session.userId) { mutableStateOf<Set<String>>(emptySet()) }
    var relationTab by remember(session.userId) { mutableStateOf("followers") }
    var relationRows by remember(session.userId) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var relationProfiles by remember(session.userId) { mutableStateOf<Map<String, JSONObject>>(emptyMap()) }
    var relationsLoading by remember(session.userId) { mutableStateOf(false) }
    var relationActionIds by remember(session.userId) { mutableStateOf<Set<String>>(emptySet()) }
    var body by remember { mutableStateOf("") }
    var attachmentUrl by remember { mutableStateOf("") }
    var selectedAttachmentUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAttachmentName by remember { mutableStateOf("") }
    var voiceFile by remember { mutableStateOf<File?>(null) }
    var voiceRecording by remember { mutableStateOf(false) }
    var voiceRecordingSeconds by remember { mutableIntStateOf(0) }
    var voicePlaying by remember { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf("") }
    var voiceRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var voicePlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var remoteAudioPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var remoteAudioPlayingUrl by remember { mutableStateOf("") }
    var signedMediaUrls by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var error by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(voiceRecording) {
        voiceRecordingSeconds = 0
        while (voiceRecording) {
            delay(1000)
            voiceRecordingSeconds += 1
        }
    }
    val inboxFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        disabledTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            voicePlayer?.release()
            voicePlayer = null
            voicePlaying = false
            voiceFile?.delete()
            voiceFile = null
        }
        selectedAttachmentUri = uri
        selectedAttachmentName = uri?.lastPathSegment?.substringAfterLast('/')?.take(100).orEmpty()
        if (uri != null) attachmentUrl = ""
    }
    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                val output = File(context.cacheDir, "inbox-voice-${java.util.UUID.randomUUID()}.m4a")
                val recorder = MediaRecorder()
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(96000)
                recorder.setAudioSamplingRate(44100)
                recorder.setOutputFile(output.absolutePath)
                recorder.prepare()
                recorder.start()
                voiceRecorder = recorder
                voiceFile = output
                voiceRecording = true
                voiceError = ""
            } catch (e: Exception) {
                runCatching { voiceRecorder?.release() }
                voiceRecorder = null
                voiceRecording = false
                voiceError = e.message ?: "Voice recording शुरू नहीं हुई।"
            }
        } else voiceError = "Voice note के लिए Microphone permission आवश्यक है।"
    }

    fun startVoiceNote() {
        selectedAttachmentUri = null
        selectedAttachmentName = ""
        attachmentUrl = ""
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            try {
                val output = File(context.cacheDir, "inbox-voice-${java.util.UUID.randomUUID()}.m4a")
                val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(96000)
                recorder.setAudioSamplingRate(44100)
                recorder.setOutputFile(output.absolutePath)
                recorder.prepare()
                recorder.start()
                voiceRecorder = recorder
                voiceFile = output
                voiceRecording = true
                voiceError = ""
            } catch (e: Exception) {
                runCatching { voiceRecorder?.release() }
                voiceRecorder = null
                voiceRecording = false
                voiceError = e.message ?: "Voice recording शुरू नहीं हुई।"
            }
        } else microphonePermission.launch(android.Manifest.permission.RECORD_AUDIO)
    }

    fun stopVoiceNote() {
        val recorder = voiceRecorder ?: return
        try {
            recorder.stop()
            voiceError = ""
        } catch (e: Exception) {
            voiceFile?.delete()
            voiceFile = null
            voiceError = "रिकॉर्डिंग बहुत छोटी थी। दोबारा रिकॉर्ड करें।"
        } finally {
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
            voiceRecorder = null
            voiceRecording = false
        }
    }

    fun playVoiceNote() {
        val file = voiceFile ?: return
        try {
            voicePlayer?.release()
            voicePlayer = android.media.MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { voicePlaying = false }
                prepare()
                start()
            }
            voicePlaying = true
            voiceError = ""
        } catch (e: Exception) {
            voicePlaying = false
            voiceError = e.message ?: "Voice note preview नहीं चल सकी।"
        }
    }

    fun playRemoteAudio(url: String) {
        try {
            remoteAudioPlayer?.release()
            remoteAudioPlayer = null
            remoteAudioPlayingUrl = url
            remoteAudioPlayer = android.media.MediaPlayer().apply {
                setDataSource(url)
                setOnPreparedListener { player ->
                    player.start()
                    remoteAudioPlayingUrl = url
                }
                setOnCompletionListener {
                    remoteAudioPlayingUrl = ""
                    remoteAudioPlayer?.release()
                    remoteAudioPlayer = null
                }
                setOnErrorListener { _, _, _ ->
                    remoteAudioPlayingUrl = ""
                    remoteAudioPlayer?.release()
                    remoteAudioPlayer = null
                    true
                }
                prepareAsync()
            }
            voiceError = ""
        } catch (e: Exception) {
            remoteAudioPlayingUrl = ""
            voiceError = e.message ?: "Voice message नहीं चल सका।"
        }
    }

    DisposableEffect(session.userId) {
        onDispose {
            runCatching { voiceRecorder?.stop() }
            runCatching { voiceRecorder?.release() }
            runCatching { voicePlayer?.release() }
            runCatching { remoteAudioPlayer?.release() }
            voiceFile?.delete()
        }
    }

    val peers = remember(messages, session.userId) {
        messages.mapNotNull { row ->
            val sender = row.optString("sender_id")
            val recipient = row.optString("recipient_id")
            (if (sender == session.userId) recipient else sender).takeIf { it.isNotBlank() }
        }.distinct()
    }
    val thread = remember(messages, peer, session.userId) {
        messages.filter {
            val sender = it.optString("sender_id")
            val recipient = it.optString("recipient_id")
            (sender == session.userId && recipient == peer) ||
                (sender == peer && recipient == session.userId)
        }.sortedBy { it.optString("created_at") }
    }
    LaunchedEffect(thread, session.userId) {
        val paths = thread.map { it.optString("media_url") }
            .filter { it.isNotBlank() && !it.startsWith("https://") }
            .distinct()
        val resolved = mutableMapOf<String, String>()
        for (path in paths) {
            try {
                resolved[path] = NativeSupabase.createSignedObjectUrl("message-media", path, session)
            } catch (_: Exception) {
                // Keep unavailable private attachments hidden; refresh can retry.
            }
        }
        signedMediaUrls = resolved
    }

    val unreadByPeer = remember(messages, session.userId) {
        messages.filter {
            it.optString("recipient_id") == session.userId && it.isNull("read_at")
        }.groupingBy { it.optString("sender_id") }.eachCount()
    }
    val totalUnread = remember(unreadByPeer) { unreadByPeer.values.sum() }

    LaunchedEffect(peerSearch, session.userId) {
        val term = peerSearch.trim().replace("%", "").replace("*", "").replace(",", " ")
            .replace("(", " ").replace(")", " ")
        if (term.length < 2) {
            creatorResults = emptyList()
        } else {
            delay(300)
            try {
                val filter = Uri.encode("(username.ilike.*$term*,full_name.ilike.*$term*)")
                val rows = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url&or=$filter&order=username.asc&limit=15",
                    session
                )
                creatorResults = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
                    .filter { it.optString("user_id") != session.userId }
            } catch (_: Exception) { creatorResults = emptyList() }
        }
    }

    LaunchedEffect(peers.joinToString("|"), initialPeer, session.userId) {
        try {
            val ids = (peers + listOfNotNull(initialPeer)).distinct()
            if (ids.isEmpty()) {
                peerProfiles = emptyMap()
            } else {
                val idsFilter = Uri.encode("(${ids.joinToString(",")})")
                val rows = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url&user_id=in.$idsFilter",
                    session
                )
                peerProfiles = (0 until rows.length()).mapNotNull { index ->
                    rows.optJSONObject(index)
                }.associateBy { profileRow -> profileRow.optString("user_id") }
            }
        } catch (e: Exception) {
            error = e.message ?: "Creator details लोड नहीं हुए।"
        }
    }

    LaunchedEffect(session.userId, refresh) {
        followRequestsLoading = true
        try {
            val requestRows = NativeSupabase.get(
                "/rest/v1/follow_requests?select=id,requester_id,created_at,status&target_user_id=eq.${Uri.encode(session.userId)}&status=eq.pending&order=created_at.desc&limit=100",
                session
            )
            val loadedRequests = (0 until requestRows.length()).mapNotNull { index ->
                requestRows.optJSONObject(index)
            }
            followRequests = loadedRequests
            val requesterIds = loadedRequests.map { it.optString("requester_id") }
                .filter { it.isNotBlank() }.distinct()
            if (requesterIds.isEmpty()) {
                followRequestProfiles = emptyMap()
            } else {
                val idsFilter = Uri.encode("(${requesterIds.joinToString(",")})")
                val profileRows = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url,bio&user_id=in.${idsFilter}",
                    session
                )
                followRequestProfiles = (0 until profileRows.length()).mapNotNull { index ->
                    profileRows.optJSONObject(index)
                }.associateBy { it.optString("user_id") }
            }
        } catch (e: Exception) {
            error = e.message ?: "Follow Requests लोड नहीं हुईं।"
        } finally {
            followRequestsLoading = false
        }
    }

    LaunchedEffect(session.userId, refresh, relationTab) {
        relationsLoading = true
        error = ""
        try {
            val column = if (relationTab == "followers") "follower_id" else "following_id"
            val filterColumn = if (relationTab == "followers") "following_id" else "follower_id"
            val rows = NativeSupabase.get(
                "/rest/v1/followers?select=follower_id,following_id,created_at&$filterColumn=eq.${Uri.encode(session.userId)}&order=created_at.desc&limit=200",
                session
            )
            relationRows = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            val ids = relationRows.mapNotNull { row ->
                row.optString(column).takeIf { it.isNotBlank() }
            }.distinct()
            relationProfiles = if (ids.isEmpty()) emptyMap() else {
                val encodedIds = Uri.encode("(${ids.joinToString(",")})")
                val profiles = NativeSupabase.get(
                    "/rest/v1/creator_public_profiles?select=user_id,username,full_name,avatar_url,bio&user_id=in.$encodedIds",
                    session
                )
                (0 until profiles.length()).mapNotNull { profiles.optJSONObject(it) }
                    .associateBy { it.optString("user_id") }
            }
        } catch (e: Exception) {
            error = e.message ?: "Followers/Following सूची लोड नहीं हुई।"
            relationRows = emptyList()
            relationProfiles = emptyMap()
        } finally {
            relationsLoading = false
        }
    }

    var realtimeStatus by remember(session.userId) { mutableStateOf("Realtime connecting…") }
    var followRealtimeStatus by remember(session.userId) { mutableStateOf("Follow sync connecting…") }

    DisposableEffect(session.userId, session.accessToken) {
        val followRealtime = NativeFollowRealtime.observe(
            session = session,
            creatorId = session.userId,
            onChange = {
                scope.launch { refresh++ }
            },
            onStatus = { status ->
                scope.launch { followRealtimeStatus = status }
            }
        )
        followRealtime.start()
        onDispose { followRealtime.close() }
    }

    DisposableEffect(session.userId, session.accessToken) {
        val realtime = NativeRealtimeMessages(
            accessToken = session.accessToken,
            userId = session.userId,
            onChange = {
                scope.launch { refresh++ }
            },
            onStatus = { status ->
                scope.launch { realtimeStatus = status }
            }
        )
        realtime.connect()
        onDispose { realtime.close() }
    }

    LaunchedEffect(peer, messages, session.userId) {
        if (peer.isNotBlank()) {
            val unreadIds = messages.filter {
                it.optString("sender_id") == peer &&
                    it.optString("recipient_id") == session.userId && it.isNull("read_at")
            }.map { it.optString("id") }.filter { it.isNotBlank() }
            if (unreadIds.isNotEmpty()) {
                val readAt = java.time.Instant.now().toString()
                try {
                    val ids = Uri.encode("(${unreadIds.joinToString(",")})")
                    NativeSupabase.patch(
                        "/rest/v1/messages?id=in.$ids&recipient_id=eq.${Uri.encode(session.userId)}",
                        JSONObject().put("read_at", readAt),
                        session
                    )
                    messages = messages.map { item ->
                        if (item.optString("id") in unreadIds) JSONObject(item.toString()).put("read_at", readAt)
                        else item
                    }
                } catch (e: Exception) {
                    error = e.message ?: "Read receipt अपडेट नहीं हुआ।"
                }
            }
        }
    }

    LaunchedEffect(session.userId, refresh) {
        busy = true
        error = ""
        try {
            val filter = Uri.encode("(sender_id.eq.${session.userId},recipient_id.eq.${session.userId})")
            val rows = NativeSupabase.get(
                "/rest/v1/messages?select=id,conversation_id,sender_id,recipient_id,body,media_url,created_at,read_at&or=$filter&order=created_at.desc&limit=250",
                session
            )
            val loadedMessages = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            messages = loadedMessages
            if (peer.isBlank()) {
                peer = loadedMessages.firstNotNullOfOrNull { item ->
                    val sender = item.optString("sender_id")
                    val recipient = item.optString("recipient_id")
                    (if (sender == session.userId) recipient else sender).takeIf { it.isNotBlank() }
                }.orEmpty()
            }
        } catch (e: Exception) {
            error = e.message ?: "Inbox लोड नहीं हुई।"
        } finally { busy = false }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Inbox", style = MaterialTheme.typography.headlineSmall)
                    if (totalUnread > 0) {
                        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(20.dp)) {
                            Text("$totalUnread unread", modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Text(realtimeStatus, style = MaterialTheme.typography.labelSmall,
                    color = if (realtimeStatus.contains("connected", true)) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Followers: $followRealtimeStatus", style = MaterialTheme.typography.labelSmall,
                    color = if (followRealtimeStatus == "Connected") MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { refresh++ }, enabled = !busy) { Text("Refresh") }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Follow Requests", style = MaterialTheme.typography.titleMedium)
                    Text(followRequests.size.toString(), color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge)
                }
                if (followRequestsLoading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (followRequests.isEmpty()) {
                    Text("अभी कोई Pending Follow Request नहीं है।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(followRequests, key = { it.optString("id") }) { request ->
                            val requestId = request.optString("id")
                            val requesterId = request.optString("requester_id")
                            val profile = followRequestProfiles[requesterId]
                            val actionBusy = requestId in requestActionIds
                            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                AsyncImage(
                                    model = profile?.optString("avatar_url")?.takeIf { it.startsWith("https://") },
                                    contentDescription = "Follow requester avatar",
                                    modifier = Modifier.size(40.dp).clip(CircleShape)
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Text(profile?.optString("full_name").orEmpty().ifBlank {
                                        profile?.optString("username").orEmpty().ifBlank { "New Star Creator" }
                                    }, style = MaterialTheme.typography.titleSmall)
                                    Text("आपको Follow करना चाहते हैं",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Button(enabled = !actionBusy && requestId.isNotBlank() && requesterId.isNotBlank(),
                                        onClick = {
                                            scope.launch {
                                                requestActionIds = requestActionIds + requestId
                                                error = ""
                                                try {
                                                    NativeSupabase.patch(
                                                        "/rest/v1/follow_requests?id=eq.${Uri.encode(requestId)}&target_user_id=eq.${Uri.encode(session.userId)}&status=eq.pending",
                                                        JSONObject().put("status", "accepted"),
                                                        session
                                                    )
                                                    try {
                                                        NativeSupabase.post(
                                                            "/rest/v1/followers",
                                                            JSONObject().put("follower_id", requesterId)
                                                                .put("following_id", session.userId),
                                                            session
                                                        )
                                                    } catch (insertError: Exception) {
                                                        val message = insertError.message.orEmpty()
                                                        if (!message.contains("duplicate", true) &&
                                                            !message.contains("unique", true)) throw insertError
                                                    }
                                                    followRequests = followRequests.filterNot {
                                                        it.optString("id") == requestId
                                                    }
                                                } catch (e: Exception) {
                                                    error = e.message ?: "Follow Request स्वीकार नहीं हुई।"
                                                } finally {
                                                    requestActionIds = requestActionIds - requestId
                                                }
                                            }
                                        }) { Text(if (actionBusy) "…" else "Accept") }
                                    OutlinedButton(enabled = !actionBusy && requestId.isNotBlank(),
                                        onClick = {
                                            scope.launch {
                                                requestActionIds = requestActionIds + requestId
                                                error = ""
                                                try {
                                                    NativeSupabase.patch(
                                                        "/rest/v1/follow_requests?id=eq.${Uri.encode(requestId)}&target_user_id=eq.${Uri.encode(session.userId)}&status=eq.pending",
                                                        JSONObject().put("status", "rejected"),
                                                        session
                                                    )
                                                    followRequests = followRequests.filterNot {
                                                        it.optString("id") == requestId
                                                    }
                                                } catch (e: Exception) {
                                                    error = e.message ?: "Follow Request अस्वीकार नहीं हुई।"
                                                } finally {
                                                    requestActionIds = requestActionIds - requestId
                                                }
                                            }
                                        }) { Text("Decline") }
                                }
                            }
                        }
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Community", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = relationTab == "followers",
                        onClick = { relationTab = "followers" },
                        label = { Text("Followers") }
                    )
                    FilterChip(
                        selected = relationTab == "following",
                        onClick = { relationTab = "following" },
                        label = { Text("Following") }
                    )
                    Text("${relationRows.size}", style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 10.dp))
                }
                if (relationsLoading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (relationRows.isEmpty()) {
                    Text(
                        if (relationTab == "followers") "अभी कोई follower नहीं है।" else "आप अभी किसी को follow नहीं करते।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 190.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(relationRows, key = { row ->
                            if (relationTab == "followers") row.optString("follower_id") else row.optString("following_id")
                        }) { relation ->
                            val creatorId = if (relationTab == "followers") {
                                relation.optString("follower_id")
                            } else relation.optString("following_id")
                            val profile = relationProfiles[creatorId]
                            val actionBusy = creatorId in relationActionIds
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = profile?.optString("avatar_url")?.takeIf { it.startsWith("https://") },
                                    contentDescription = "Creator avatar",
                                    modifier = Modifier.size(38.dp).clip(CircleShape)
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Text(
                                        profile?.optString("full_name").orEmpty().ifBlank {
                                            profile?.optString("username").orEmpty().ifBlank { "New Star Creator" }
                                        },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    profile?.optString("username")?.takeIf { it.isNotBlank() }?.let {
                                        Text("@$it", style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (relationTab == "following") {
                                    OutlinedButton(enabled = !actionBusy, onClick = {
                                        scope.launch {
                                            relationActionIds = relationActionIds + creatorId
                                            try {
                                                NativeSupabase.delete(
                                                    "/rest/v1/followers?follower_id=eq.${Uri.encode(session.userId)}&following_id=eq.${Uri.encode(creatorId)}",
                                                    session
                                                )
                                                relationRows = relationRows.filterNot {
                                                    it.optString("following_id") == creatorId
                                                }
                                                refresh++
                                            } catch (e: Exception) {
                                                error = e.message ?: "Unfollow नहीं हुआ।"
                                            } finally {
                                                relationActionIds = relationActionIds - creatorId
                                            }
                                        }
                                    }) { Text(if (actionBusy) "…" else "Following") }
                                }
                            }
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            value = peerSearch,
            onValueChange = { peerSearch = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Creator का नाम या @username खोजें") },
            singleLine = true,
            colors = newStarTextFieldColors()
        )
        if (creatorResults.isNotEmpty()) {
            LazyColumn(Modifier.heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(creatorResults) { creator ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            val selectedId = creator.optString("user_id")
                            peerProfiles = peerProfiles + (selectedId to JSONObject(creator.toString()))
                            peer = selectedId
                            peerSearch = ""
                            creatorResults = emptyList()
                        }.padding(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = creator.optString("avatar_url").takeIf { it.startsWith("https://") },
                            contentDescription = "Creator avatar",
                            modifier = Modifier.size(36.dp).clip(CircleShape)
                        )
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(creator.optString("full_name").ifBlank { creator.optString("username") })
                            Text("@${creator.optString("username")}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        if (peers.isNotEmpty()) {
            Text("Conversations", style = MaterialTheme.typography.titleMedium)
            LazyColumn(Modifier.heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(peers) { id ->
                    val latest = messages.firstOrNull {
                        it.optString("sender_id") == id || it.optString("recipient_id") == id
                    }
                    val profile = peerProfiles[id]
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { peer = id },
                        color = if (peer == id) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(Modifier.padding(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            AsyncImage(
                                model = profile?.optString("avatar_url")?.takeIf { it.startsWith("https://") },
                                contentDescription = "Creator avatar",
                                modifier = Modifier.size(38.dp).clip(CircleShape)
                            )
                            Column(Modifier.padding(start = 10.dp)) {
                                Text(profile?.optString("full_name").orEmpty().ifBlank {
                                    profile?.optString("username").orEmpty().ifBlank { "Creator" }
                                })
                                Text("@${profile?.optString("username").orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall)
                                val unread = unreadByPeer[id] ?: 0
                                if (unread > 0) {
                                    Text("$unread unread", color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelSmall)
                                }
                                Text(latest?.optString("body").orEmpty().ifBlank { "Media message" },
                                    maxLines = 1, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        Text("Selected creator: " + (peerProfiles[peer]?.optString("full_name").orEmpty()
            .ifBlank { peerProfiles[peer]?.optString("username").orEmpty().ifBlank { peer } }))
        OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(),
            label = { Text("Message") }, minLines = 2, colors = newStarTextFieldColors())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedButton(
                enabled = !busy,
                onClick = { attachmentPicker.launch(arrayOf("image/*", "video/*", "audio/*", "application/pdf")) }
            ) { Text("Attach file") }
            if (selectedAttachmentName.isNotBlank()) {
                Text(selectedAttachmentName, modifier = Modifier.weight(1f),
                    maxLines = 1, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    selectedAttachmentUri = null
                    selectedAttachmentName = ""
                }, enabled = !busy) { Text("Remove") }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Button(
                enabled = !busy && !voiceRecording,
                onClick = { startVoiceNote() }
            ) { Text("🎙 Record voice") }
            if (voiceRecording) {
                Button(onClick = { stopVoiceNote() }, colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error
                )) { Text("Stop recording") }
                Text("● " + (voiceRecordingSeconds / 60) + ":" + (voiceRecordingSeconds % 60).toString().padStart(2, '0'),
                    color = MaterialTheme.colorScheme.error)
            } else if (voiceFile != null) {
                OutlinedButton(onClick = { if (voicePlaying) {
                    voicePlayer?.pause()
                    voicePlaying = false
                } else playVoiceNote() }, enabled = !busy) {
                    Text(if (voicePlaying) "Pause preview" else "Play preview")
                }
                TextButton(onClick = {
                    voicePlayer?.release()
                    voicePlayer = null
                    voicePlaying = false
                    voiceFile?.delete()
                    voiceFile = null
                }, enabled = !busy) { Text("Remove voice") }
            }
        }
        if (voiceError.isNotBlank()) Text(voiceError, color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = attachmentUrl,
            onValueChange = { attachmentUrl = it.trim(); if (it.isNotBlank()) {
                selectedAttachmentUri = null
                selectedAttachmentName = ""
            } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("External HTTPS link (optional)") },
            singleLine = true,
            colors = newStarTextFieldColors()
        )
        Text("Private attachments Supabase Storage में upload होते हैं और केवल chat के सदस्यों को उपलब्ध रहते हैं। अधिकतम 20 MB।",
            style = MaterialTheme.typography.labelSmall)
        Button(enabled = !busy && peer.isNotBlank() &&
            (body.isNotBlank() || attachmentUrl.isNotBlank() || selectedAttachmentUri != null || voiceFile != null) && !voiceRecording, onClick = {
            busy = true
            val messageText = body.trim()
            val mediaLink = attachmentUrl.trim()
            val mediaUri = selectedAttachmentUri
            val recordedVoice = voiceFile
            val target = peer.trim()
            scope.launch {
                try {
                    require(target != session.userId) { "आप खुद को Message नहीं भेज सकते।" }
                    require(messageText.length <= 5000) { "Message 5000 अक्षरों से छोटा रखें।" }
                    require(mediaLink.isBlank() || (mediaLink.startsWith("https://") &&
                        Uri.parse(mediaLink).host?.isNotBlank() == true)) {
                        "External attachment के लिए valid HTTPS link डालें।"
                    }
                    var storedMedia = mediaLink
                    if (recordedVoice != null) {
                        val bytes = withContext(Dispatchers.IO) { recordedVoice.readBytes() }
                        require(bytes.isNotEmpty() && bytes.size <= 20 * 1024 * 1024) {
                            "Voice note 20 MB से छोटी होनी चाहिए।"
                        }
                        val objectPath = "${session.userId}/${java.util.UUID.randomUUID()}.m4a"
                        storedMedia = NativeSupabase.uploadPrivateObject(
                            "message-media", objectPath, bytes, "audio/mp4", session
                        )
                    } else if (mediaUri != null) {
                        val mime = context.contentResolver.getType(mediaUri) ?: "application/octet-stream"
                        require(mime.startsWith("image/") || mime.startsWith("video/") ||
                            mime.startsWith("audio/") || mime == "application/pdf") {
                            "यह file type भेजने की अनुमति नहीं है।"
                        }
                        val bytes = withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(mediaUri)?.use { it.readBytes() }
                        } ?: error("चुनी गई file पढ़ी नहीं जा सकी।")
                        require(bytes.isNotEmpty() && bytes.size <= 20 * 1024 * 1024) {
                            "Attachment 20 MB से छोटी होनी चाहिए।"
                        }
                        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                            ?.lowercase()?.takeIf { it.matches(Regex("[a-z0-9]{1,8}")) } ?: "bin"
                        val objectPath = "${session.userId}/${java.util.UUID.randomUUID()}.$extension"
                        storedMedia = NativeSupabase.uploadPrivateObject(
                            "message-media", objectPath, bytes, mime, session
                        )
                    }
                    val conversation = stableConversationId(session.userId, target)
                    val payload = JSONObject()
                        .put("conversation_id", conversation)
                        .put("sender_id", session.userId)
                        .put("recipient_id", target)
                        .put("body", messageText)
                    if (storedMedia.isNotBlank()) payload.put("media_url", storedMedia)
                    NativeSupabase.post("/rest/v1/messages", payload, session)
                    body = ""
                    attachmentUrl = ""
                    selectedAttachmentUri = null
                    selectedAttachmentName = ""
                    voicePlayer?.release()
                    voicePlayer = null
                    voicePlaying = false
                    voiceFile?.delete()
                    voiceFile = null
                    refresh++
                } catch (e: Exception) { error = e.message ?: "Message नहीं भेजा गया।" }
                finally { busy = false }
            }
        }) { Text(if (busy) "Uploading / sending…" else "Send Message") }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Text("Selected conversation", style = MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(thread) { item ->
                val own = item.optString("sender_id") == session.userId
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (own) Arrangement.End else Arrangement.Start) {
                    Card(colors = CardDefaults.cardColors(
                        containerColor = if (own) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    )) {
                        Column(Modifier.padding(10.dp)) {
                            Text(if (own) "You" else peerProfiles[peer]?.optString("full_name").orEmpty().ifBlank { peerProfiles[peer]?.optString("username").orEmpty().ifBlank { "Creator" } }, style = MaterialTheme.typography.labelSmall)
                            val messageBody = item.optString("body")
                            if (messageBody.isNotBlank()) Text(messageBody)
                            val mediaUrl = item.optString("media_url")
                            val resolvedMediaUrl = if (mediaUrl.startsWith("https://")) mediaUrl
                                else signedMediaUrls[mediaUrl].orEmpty()
                            if (resolvedMediaUrl.isNotBlank()) {
                                val lowerUrl = mediaUrl.lowercase().substringBefore("?")
                                if (listOf(".jpg", ".jpeg", ".png", ".webp", ".gif").any { lowerUrl.endsWith(it) }) {
                                    AsyncImage(
                                        model = resolvedMediaUrl,
                                        contentDescription = "Private message image attachment",
                                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                } else if (listOf(".m4a", ".mp3", ".aac", ".wav", ".ogg", ".mp4").any { lowerUrl.endsWith(it) }) {
                                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                        Button(onClick = {
                                            if (remoteAudioPlayingUrl == resolvedMediaUrl) {
                                                runCatching { remoteAudioPlayer?.pause() }
                                                remoteAudioPlayer?.release()
                                                remoteAudioPlayer = null
                                                remoteAudioPlayingUrl = ""
                                            } else playRemoteAudio(resolvedMediaUrl)
                                        }) {
                                            Text(if (remoteAudioPlayingUrl == resolvedMediaUrl) "Stop voice" else "Play voice note")
                                        }
                                        Text("Audio message", style = MaterialTheme.typography.labelSmall)
                                    }
                                } else {
                                    TextButton(onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resolvedMediaUrl)))
                                        }.onFailure { error = "Attachment खोलने के लिए compatible app नहीं मिला।" }
                                    }) { Text("Open attachment") }
                                }
                            } else if (mediaUrl.isNotBlank()) {
                                Text("Private attachment लोड हो रहा है या उपलब्ध नहीं है।",
                                    style = MaterialTheme.typography.labelSmall)
                            }
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.optString("created_at"), style = MaterialTheme.typography.labelSmall)
                                if (own) {
                                    Text(
                                        if (!item.isNull("read_at")) "Seen" else "Sent",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!item.isNull("read_at")) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}



@Composable
private fun NativeCameraStudio(onVideoReady: (Uri) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }
    var cameraGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    var audioGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    var permissionMessage by remember { mutableStateOf("") }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var recording by remember { mutableStateOf(false) }
    var stopRequested by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var capture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var activeRecording by remember { mutableStateOf<androidx.camera.video.Recording?>(null) }
    var cameraError by remember { mutableStateOf("") }
    var recordedUri by remember { mutableStateOf<Uri?>(null) }
    val recordedPlayer = remember(recordedUri) {
        recordedUri?.let { uri ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = false
            }
        }
    }
    DisposableEffect(recordedPlayer) {
        onDispose { recordedPlayer?.release() }
    }
    val previewView = remember { PreviewView(context).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        scaleType = PreviewView.ScaleType.FILL_CENTER
    } }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        cameraGranted = result[android.Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        audioGranted = result[android.Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        permissionMessage = if (cameraGranted && !audioGranted) "Microphone अनुमति नहीं मिली; वीडियो बिना आवाज़ रिकॉर्ड होगा।" else ""
        if (!cameraGranted) onClose()
    }
    LaunchedEffect(Unit) {
        if (!cameraGranted) {
            permissionLauncher.launch(arrayOf(android.Manifest.permission.CAMERA, android.Manifest.permission.RECORD_AUDIO))
        }
    }
    LaunchedEffect(cameraGranted, lensFacing, recordedUri) {
        if (!cameraGranted) return@LaunchedEffect
        try {
            val future = ProcessCameraProvider.getInstance(context)
            if (recordedUri != null) {
                runCatching { future.get().unbindAll() }
                capture = null
                return@LaunchedEffect
            }
            val provider = kotlinx.coroutines.suspendCancellableCoroutine<ProcessCameraProvider> { continuation ->
                future.addListener({
                    try { continuation.resume(future.get()) }
                    catch (error: Throwable) { continuation.resumeWithException(error) }
                }, mainExecutor)
            }
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD)).build()
            val videoCapture = VideoCapture.withOutput(recorder)
            val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, videoCapture)
            capture = videoCapture
            cameraError = ""
        } catch (error: Exception) { cameraError = error.message ?: "Camera शुरू नहीं हो सका।" }
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Native Camera Studio", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onClose, enabled = !recording) { Text("Close") }
        }
        if (!cameraGranted) {
            Spacer(Modifier.fillMaxWidth().height(320.dp))
        } else if (recordedUri != null) {
            Text("Recording preview · पसंद आए तो Use Video दबाएँ")
            AndroidView(
                factory = { viewContext -> PlayerView(viewContext).apply {
                    player = recordedPlayer
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                } },
                update = { it.player = recordedPlayer },
                modifier = Modifier.fillMaxWidth().height(320.dp)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        recordedPlayer?.pause()
                        runCatching { context.contentResolver.delete(recordedUri!!, null, null) }
                        recordedUri = null
                        cameraError = ""
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Retake") }
                Button(
                    onClick = { recordedUri?.let(onVideoReady) },
                    modifier = Modifier.weight(1f)
                ) { Text("Use Video") }
            }
        } else {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxWidth().height(320.dp))
            Text(if (recording) "Recording चालू · ${recordingSeconds}s / 600s" else "HD recording · अधिकतम 10 मिनट")
            if (!audioGranted) {
                TextButton(onClick = { permissionLauncher.launch(arrayOf(android.Manifest.permission.RECORD_AUDIO)) }, enabled = !recording) {
                    Text("Enable Microphone")
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK },
                    enabled = !recording && capture != null,
                    modifier = Modifier.weight(1f)
                ) { Text("Switch Camera") }
                Button(
                    onClick = {
                        val currentCapture = capture ?: return@Button
                        if (recording) {
                            if (!stopRequested) { stopRequested = true; activeRecording?.stop() }
                        } else {
                            val values = ContentValues().apply {
                                put(MediaStore.Video.Media.DISPLAY_NAME, "newstar-camera-${System.currentTimeMillis()}.mp4")
                                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/New Star")
                                }
                            }
                            val options = MediaStoreOutputOptions.Builder(
                                context.contentResolver,
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            ).setContentValues(values).build()
                            var pending: PendingRecording = currentCapture.output.prepareRecording(context, options)
                            if (audioGranted) pending = pending.withAudioEnabled()
                            activeRecording = pending.start(mainExecutor) { event ->
                                when (event) {
                                    is VideoRecordEvent.Start -> { recording = true; stopRequested = false; recordingSeconds = 0 }
                                    is VideoRecordEvent.Status -> {
                                        recordingSeconds = (event.recordingStats.recordedDurationNanos / 1_000_000_000L).toInt().coerceAtMost(600)
                                        if (recordingSeconds >= 600 && !stopRequested) { stopRequested = true; activeRecording?.stop() }
                                    }
                                    is VideoRecordEvent.Finalize -> {
                                        recording = false
                                        stopRequested = false
                                        recordingSeconds = 0
                                        activeRecording = null
                                        val savedUri = event.outputResults.outputUri
                                        if (event.hasError() || savedUri == Uri.EMPTY) {
                                            if (savedUri != Uri.EMPTY) runCatching { context.contentResolver.delete(savedUri, null, null) }
                                            cameraError = event.cause?.message ?: "Recording save नहीं हुई।"
                                        } else {
                                            recordedUri = savedUri
                                            cameraError = ""
                                        }
                                    }
                                }
                            }
                        }
                    },
                    enabled = capture != null && !stopRequested,
                    modifier = Modifier.weight(1f)
                ) { Text(if (recording) "Stop Recording" else "● Record") }
            }
        }
        if (cameraError.isNotBlank()) Text(cameraError, color = MaterialTheme.colorScheme.error)
    }
}

private fun deleteNativeEditorTemp(context: Context, uri: Uri?) {
    val path = uri?.path ?: return
    runCatching {
        val file = java.io.File(path).canonicalFile
        val cache = context.cacheDir.canonicalFile
        if (file.parentFile == cache && file.name.startsWith("newstar-edit-") && file.isFile) {
            file.delete()
        }
    }
}

@Composable
fun NativeUploadScreen(session: NativeSession, onBack: () -> Unit) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var hashtags by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("General") }
    var categoryOptions by remember { mutableStateOf(NativeVideoUploadPolicy.DEFAULT_CATEGORIES) }
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showVisibilityMenu by remember { mutableStateOf(false) }
    var showAudienceMenu by remember { mutableStateOf(false) }
    var visibility by remember { mutableStateOf("public") }
    var audienceType by remember { mutableStateOf("all") }
    var mediaKind by remember { mutableStateOf("video") }
    var affiliateLink by remember { mutableStateOf("") }
    var locationQuery by remember { mutableStateOf("") }
    var locationResults by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var locationSearchMessage by remember { mutableStateOf("लोकेशन जोड़ना वैकल्पिक है।") }
    var selectedLocation by remember { mutableStateOf<JSONObject?>(null) }
    var locationVisibility by remember { mutableStateOf("public") }
    var progress by remember { mutableIntStateOf(0) }
    var editingProgress by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("60 सेकंड तक Shorts और 10 मिनट तक Long Video चुनें।") }
    var uploading by remember { mutableStateOf(false) }
    var hasRecoverableUpload by remember { mutableStateOf(false) }
    val uploadWorkName = remember(session.userId) { NativeVideoUploadWork.uniqueName(session.userId) }
    val uploadWorkInfos by WorkManager.getInstance(context)
        .getWorkInfosForUniqueWorkLiveData(uploadWorkName)
        .observeAsState(initial = emptyList())
    val activeUploadWork = uploadWorkInfos.firstOrNull {
        it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.BLOCKED
    }
    LaunchedEffect(uploadWorkInfos) {
        // Prefer the active request when WorkManager still returns an older
        // completed request under the same unique-work name.
        val info = uploadWorkInfos.firstOrNull {
            it.state == WorkInfo.State.ENQUEUED ||
                it.state == WorkInfo.State.RUNNING ||
                it.state == WorkInfo.State.BLOCKED
        } ?: uploadWorkInfos.firstOrNull()
        if (info != null) {
            val savedDraft = NativeUploadDraftStore.load(context, session.userId)
            if (selected == null && savedDraft != null) {
                selected = Uri.parse(savedDraft.optString("uri"))
                title = savedDraft.optString("title")
                description = savedDraft.optString("description")
                hashtags = savedDraft.optString("hashtags")
                category = savedDraft.optString("category", "General")
            }
            when (info.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> {
                    uploading = true
                    hasRecoverableUpload = true
                    progress = info.progress.getInt("progress", progress).coerceIn(0, 100)
                    status = info.progress.getString("message") ?: "Background upload queue में है।"
                }
                WorkInfo.State.SUCCEEDED -> {
                    uploading = false
                    progress = 100
                    hasRecoverableUpload = false
                    status = info.outputData.getString("message") ?: "वीडियो upload पूरा हुआ।"
                    NativeUploadDraftStore.clear(context, session.userId)
                    deleteNativeEditorTemp(context, selected)
                    selected = null
                }
                WorkInfo.State.FAILED -> {
                    uploading = false
                    val error = info.outputData.getString("error") ?: "Background upload असफल हुआ।"
                    status = error
                    val draft = NativeUploadDraftStore.load(context, session.userId)
                    hasRecoverableUpload = draft != null
                    if (draft != null) {
                        val total = draft.optLong("size")
                        progress = if (total > 0L) ((draft.optLong("offset") * 100L) / total).toInt().coerceIn(0, 100) else 0
                    }
                }
                WorkInfo.State.CANCELLED -> {
                    uploading = false
                    val draft = NativeUploadDraftStore.load(context, session.userId)
                    hasRecoverableUpload = draft != null
                    status = if (draft != null) "Upload रोक दिया गया। Resume Upload दबाकर वहीं से जारी करें।" else "Upload रद्द किया गया।"
                }
            }
        }
    }
    var cameraStudioOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var showUploadMenu by remember { mutableStateOf(false) }
    var showMediaSourceMenu by remember { mutableStateOf(false) }
    var advancedUploadSettingsOpen by remember { mutableStateOf(false) }
    var trimStartSeconds by remember { mutableStateOf("0") }
    var trimEndSeconds by remember { mutableStateOf("") }
    var sourceDurationSeconds by remember { mutableIntStateOf(0) }
    var sourceWidth by remember { mutableIntStateOf(0) }
    var sourceHeight by remember { mutableIntStateOf(0) }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var muteOriginalAudio by remember { mutableStateOf(false) }
    var originalAudioVolume by remember { mutableFloatStateOf(1f) }
    var selectedFilter by remember { mutableStateOf("none") }
    var centerCrop by remember { mutableStateOf(false) }
    var exportSpeed by remember { mutableFloatStateOf(1f) }
    var overlayText by remember { mutableStateOf("") }
    var subtitleStartSeconds by remember { mutableStateOf("0") }
    var subtitleEndSeconds by remember { mutableStateOf("0") }
    var previewPositionMs by remember { mutableLongStateOf(0L) }
    var overlayTextSize by remember { mutableIntStateOf(24) }
    var overlayTextColor by remember { mutableStateOf("#FFFFFF") }
    var overlayTextPosition by remember { mutableStateOf("center") }
    var overlayTextX by remember { mutableFloatStateOf(0f) }
    var overlayTextY by remember { mutableFloatStateOf(0f) }
    var previewTextSize by remember { mutableStateOf(IntSize.Zero) }
    var videoInfoExpanded by remember { mutableStateOf(false) }
    var videoInfoDetails by remember { mutableStateOf("") }
    var splitAtSeconds by remember { mutableStateOf("") }
    var splitParts by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var musicUri by remember { mutableStateOf<Uri?>(null) }
    var showMusicSearch by remember { mutableStateOf(false) }
    var musicSearchQuery by remember { mutableStateOf("") }
    var deviceMusic by remember { mutableStateOf<List<Triple<String, String, Uri>>>(emptyList()) }
    var audioLibraryMessage by remember { mutableStateOf("फोन में उपलब्ध गाने लोड हो रहे हैं…") }
    var hasAudioLibraryPermission by remember { mutableStateOf(false) }
    var musicVolume by remember { mutableFloatStateOf(0.4f) }
    var voiceVolume by remember { mutableFloatStateOf(1f) }
    var voiceoverFile by remember { mutableStateOf<File?>(null) }
    var voiceRecordingFile by remember { mutableStateOf<File?>(null) }
    var voiceRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var voiceRecording by remember { mutableStateOf(false) }
    var audioStatus by remember { mutableStateOf("Music चुनें या Voice recording शुरू करें।") }
    fun inspectSelectedVideo(uri: Uri) {
        try {
            val resolver = context.contentResolver
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
            var fileSize = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) displayName = cursor.getString(nameIndex) ?: displayName
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) fileSize = cursor.getLong(sizeIndex)
                }
            }
            if (fileSize <= 0L && uri.scheme == "file") fileSize = uri.path?.let(::File)?.length() ?: 0L
            val mimeType = resolver.getType(uri) ?: "Unknown"
            val width = sourceWidth
            val height = sourceHeight
            val ratioLabel = NativeVideoEditorPolicy.videoAspectRatioLabel(width, height)
            val quality = NativeVideoEditorPolicy.videoQualityLabel(width, height)
            val sizeLabel = if (fileSize > 0L) "%.2f MB".format(fileSize / 1048576.0) else "Unavailable"
            videoInfoDetails = listOf(
                "Name: $displayName",
                "Resolution: $width × $height",
                "Aspect ratio: $ratioLabel",
                "Source quality: $quality",
                "Duration: $sourceDurationSeconds sec",
                "File size: $sizeLabel",
                "Format: $mimeType",
                "Gallery upload maximum: 600 sec (10 minutes)"
            ).joinToString("\n")
            videoInfoExpanded = true
        } catch (e: Exception) {
            status = e.message ?: "Video information पढ़ नहीं सके।"
            videoInfoExpanded = false
        }
    }
    fun acceptSelectedVideo(uri: Uri?, source: String) {
        if (uri == null) {
            status = if (source == "camera") "Camera से वीडियो वापस नहीं मिला। दोबारा रिकॉर्ड करें या Gallery चुनें।" else status
            return
        }
        val pendingDraft = NativeUploadDraftStore.load(context, session.userId)
        if (pendingDraft != null && pendingDraft.optString("uri") != uri.toString()) {
            NativeUploadDraftStore.clear(context, session.userId)
            hasRecoverableUpload = false
        }
        deleteNativeEditorTemp(context, selected)
        splitParts.forEach { deleteNativeEditorTemp(context, it) }
        selected = uri
        splitParts = emptyList()
        try {
            if (source == "gallery") {
                require(uri.scheme == "content") {
                    "Gallery से चुनी गई वीडियो का सुरक्षित file access नहीं मिला। Files app से वीडियो दोबारा चुनें।"
                }
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (error: SecurityException) {
                    throw IllegalStateException(
                        "इस Gallery provider ने background upload के लिए स्थायी file permission नहीं दी। कृपया Files app से वीडियो चुनें।",
                        error
                    )
                } catch (error: IllegalArgumentException) {
                    throw IllegalStateException(
                        "यह Gallery file background upload के लिए उपलब्ध नहीं रह सकती। कृपया Files app से वीडियो चुनें।",
                        error
                    )
                }
            }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                sourceDurationSeconds = ((retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L).toInt()
                sourceWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                sourceHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                require(sourceDurationSeconds > 0 && sourceWidth > 0 && sourceHeight > 0) { "वीडियो की अवधि या resolution पढ़ नहीं सके।" }
                if (source == "camera") require(sourceDurationSeconds <= 600) { "Camera recording 10 मिनट से अधिक है। कृपया 10 मिनट या उससे छोटा वीडियो रिकॉर्ड करें।" }
            } finally {
                retriever.release()
            }
            trimStartSeconds = "0"
            trimEndSeconds = sourceDurationSeconds.toString()
            subtitleStartSeconds = "0"
            subtitleEndSeconds = sourceDurationSeconds.toString()
            previewPositionMs = 0L
            splitAtSeconds = ""
            rotationDegrees = 0
            muteOriginalAudio = false
            originalAudioVolume = 1f
            selectedFilter = "none"
            centerCrop = false
            exportSpeed = 1f
            overlayText = ""
            overlayTextSize = 24
            overlayTextColor = "#FFFFFF"
            overlayTextPosition = "center"
            overlayTextX = 0f
            overlayTextY = 0f
            videoInfoExpanded = false
            videoInfoDetails = ""
            editing = false
            status = if (source == "camera") "Camera recording मिल गई। Native editor में बदलाव करके Publish करें।" else "वीडियो चुना गया। Trim, rotate या mute सेट करके Apply edits दबाएँ।"
        } catch (e: Exception) {
            selected = null
            status = e.message ?: "वीडियो metadata पढ़ नहीं सके।"
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        acceptSelectedVideo(uri, "gallery")
    }
    LaunchedEffect(session.userId) {
        val draft = NativeUploadDraftStore.load(context, session.userId)
        if (draft != null && draft.optBoolean("upload_complete")) {
            NativeUploadDraftStore.clear(context, session.userId)
            status = "पिछला वीडियो सफलतापूर्वक upload हो चुका है।"
        } else if (draft != null) {
            try {
                val draftUri = Uri.parse(draft.optString("uri"))
                context.contentResolver.openFileDescriptor(draftUri, "r")?.use { }
                    ?: throw IllegalStateException("पिछले upload की video file अब उपलब्ध नहीं है।")
                selected = draftUri
                title = draft.optString("title")
                description = draft.optString("description")
                category = draft.optString("category", "General")
                visibility = draft.optString("visibility", "public")
                audienceType = draft.optString("audience_type", "all")
                mediaKind = draft.optString("media_kind", "video")
                affiliateLink = draft.optString("affiliate_link")
                locationVisibility = draft.optString("location_visibility", "public")
                val savedLocation = draft.optJSONObject("location")
                selectedLocation = savedLocation
                locationQuery = savedLocation?.optString("name").orEmpty()
                sourceDurationSeconds = draft.optInt("duration")
                sourceWidth = draft.optInt("width")
                sourceHeight = draft.optInt("height")
                val total = draft.optLong("size")
                progress = if (total > 0L) ((draft.optLong("offset") * 100L) / total).toInt().coerceIn(0, 100) else 0
                hasRecoverableUpload = true
                status = if (draft.optString("video_id").isNotBlank()) {
                    "Upload पूरा हो चुका है। Publish record की पुष्टि जारी रख सकते हैं।"
                } else {
                    "पिछला अधूरा upload मिला (${progress}%)। Publish Video दबाकर वहीं से जारी करें।"
                }
            } catch (e: Exception) {
                NativeUploadDraftStore.clear(context, session.userId)
                hasRecoverableUpload = false
                status = e.message ?: "पिछला upload restore नहीं हो सका। वीडियो फिर से चुनें।"
            }
        }
    }
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            musicUri = uri
            audioStatus = "Music चुना गया। Play दबाकर Preview सुनें।"
        }
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioLibraryPermission = granted
        if (!granted) audioLibraryMessage = "गानों की सूची के लिए अनुमति दें या Browse Files से audio चुनें।"
    }
    LaunchedEffect(showMusicSearch, hasAudioLibraryPermission) {
        if (showMusicSearch && hasAudioLibraryPermission) {
            audioLibraryMessage = "फोन के गाने खोजे जा रहे हैं…"
            deviceMusic = withContext(Dispatchers.IO) {
                runCatching {
                    val found = mutableListOf<Triple<String, String, Uri>>()
                    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    val projection = arrayOf(
                        MediaStore.Audio.Media._ID,
                        MediaStore.Audio.Media.TITLE,
                        MediaStore.Audio.Media.ARTIST
                    )
                    context.contentResolver.query(
                        collection, projection, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
                        "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
                    )?.use { cursor ->
                        val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                        val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                        val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                        while (cursor.moveToNext() && found.size < 500) {
                            val id = cursor.getLong(idColumn)
                            val titleText = cursor.getString(titleColumn).orEmpty().ifBlank { "Unknown track" }
                            val artistText = cursor.getString(artistColumn).orEmpty()
                            val contentUri = android.content.ContentUris.withAppendedId(collection, id)
                            found.add(Triple(titleText, artistText, contentUri))
                        }
                    }
                    found
                }.getOrElse { emptyList() }
            }
            audioLibraryMessage = if (deviceMusic.isEmpty()) "फोन में कोई audio file नहीं मिली। Browse Files से गाना चुनें।" else "${deviceMusic.size} गाने उपलब्ध हैं।"
        }
    }
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        audioStatus = if (granted) "Microphone अनुमति मिल गई। Start Voice दबाएँ।" else "Voice recording के लिए Microphone permission जरूरी है।"
    }
    val musicPlayer = remember(musicUri) {
        musicUri?.let { uri ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = false
                repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            }
        }
    }
    val voicePlayer = remember(voiceoverFile) {
        voiceoverFile?.let { file ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
                playWhenReady = false
            }
        }
    }
    LaunchedEffect(musicPlayer, musicVolume) { musicPlayer?.volume = musicVolume }
    LaunchedEffect(voicePlayer, voiceVolume) { voicePlayer?.volume = voiceVolume }
    LaunchedEffect(editing) {
        if (!editing) {
            musicPlayer?.pause()
            voicePlayer?.pause()
        }
    }
    DisposableEffect(musicPlayer, voicePlayer) {
        onDispose { musicPlayer?.release(); voicePlayer?.release() }
    }
    val latestVoiceRecorder by rememberUpdatedState(voiceRecorder)
    val latestVoiceRecording by rememberUpdatedState(voiceRecording)
    val latestVoiceRecordingFile by rememberUpdatedState(voiceRecordingFile)
    val latestVoiceoverFile by rememberUpdatedState(voiceoverFile)
    DisposableEffect(Unit) {
        onDispose {
            latestVoiceRecorder?.let { recorder ->
                runCatching { if (latestVoiceRecording) recorder.stop() }
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
            }
            latestVoiceRecordingFile?.delete()
            latestVoiceoverFile?.delete()
        }
    }
    val scope = rememberCoroutineScope()
    fun enqueueVideoUpload(uri: Uri) {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        NativeVideoUploadWork.enqueue(
            context,
            uri,
            session.userId,
            title,
            description,
            hashtags.split(Regex("[,\\s]+")).map { it.trim().removePrefix("#") }
                .filter { it.matches(Regex("[A-Za-z0-9_]{1,50}")) }.distinct().take(30),
            category,
            visibility,
            audienceType,
            mediaKind,
            affiliateLink,
            selectedLocation?.toString(),
            locationVisibility
        )
        uploading = true
        hasRecoverableUpload = true
        progress = 0
        status = "Background upload शुरू हो गया। App की दूसरी screen खोलने पर भी upload जारी रहेगा।"
    }
    LaunchedEffect(session.accessToken) {
        try {
            val rows = NativeSupabase.get(
                "/rest/v1/app_settings?select=value&key=eq.video_categories&limit=1",
                session
            )
            val raw = rows.optJSONObject(0)?.optString("value").orEmpty()
            val parsed = runCatching { org.json.JSONArray(raw) }.getOrNull()
            val configured = if (parsed == null) emptyList() else buildList {
                for (index in 0 until parsed.length()) {
                    val value = parsed.optString(index).trim()
                    if (value.isNotBlank() && value.length <= 100) add(value)
                }
            }
            categoryOptions = NativeVideoUploadPolicy.mergeCategories(configured)
        } catch (_: Exception) {
            categoryOptions = NativeVideoUploadPolicy.DEFAULT_CATEGORIES
        }
    }
    LaunchedEffect(locationQuery, session.accessToken) {
        val query = locationQuery.trim()
        if (query.length < 2) {
            locationResults = emptyList()
            locationSearchMessage = "कम से कम 2 अक्षर लिखें।"
        } else if (selectedLocation?.optString("name") != query) {
            delay(350)
            locationSearchMessage = "दुनिया भर में जगह खोजी जा रही है…"
            try {
                val response = NativeSupabase.invokeFunction(
                    "mapbox-geocode",
                    JSONObject().put("query", query),
                    session
                )
                val features = response.optJSONArray("features")
                val found = buildList {
                    if (features != null) {
                        for (index in 0 until minOf(features.length(), 8)) {
                            val feature = features.optJSONObject(index) ?: continue
                            val center = feature.optJSONArray("center") ?: continue
                            if (center.length() != 2) continue
                            val longitude = center.optDouble(0, Double.NaN)
                            val latitude = center.optDouble(1, Double.NaN)
                            val name = feature.optString("name").trim()
                            if (name.isNotBlank() && longitude.isFinite() && latitude.isFinite() &&
                                longitude in -180.0..180.0 && latitude in -90.0..90.0) {
                                add(JSONObject().put("id", feature.optString("id"))
                                    .put("name", name.take(240))
                                    .put("longitude", longitude)
                                    .put("latitude", latitude))
                            }
                        }
                    }
                }
                locationResults = found
                locationSearchMessage = if (found.isEmpty()) "कोई जगह नहीं मिली। नाम बदलकर खोजें।" else "एक सही जगह चुनें।"
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                locationResults = emptyList()
                locationSearchMessage = error.message?.take(240) ?: "लोकेशन सर्च उपलब्ध नहीं है।"
            }
        }
    }
    BackHandler(enabled = true) {
        when {
            cameraStudioOpen -> cameraStudioOpen = false
            editing -> editing = false
            showMusicSearch -> showMusicSearch = false
            showUploadMenu -> showUploadMenu = false
            selected != null -> {
                deleteNativeEditorTemp(context, selected)
                selected = null
                splitParts.forEach { deleteNativeEditorTemp(context, it) }
                splitParts = emptyList()
                videoInfoExpanded = false
                advancedUploadSettingsOpen = false
                status = "वीडियो चयन बंद किया गया। Camera या Gallery चुनें।"
            }
            else -> onBack()
        }
    }
    val previewPlayer = remember(selected) {
        selected?.let { uri ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = false
            }
        }
    }
    DisposableEffect(previewPlayer) {
        onDispose { previewPlayer?.release() }
    }
    LaunchedEffect(previewPlayer) {
        while (true) {
            previewPositionMs = previewPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
            delay(100)
        }
    }
    if (cameraStudioOpen) {
        NativeCameraStudio(
            onVideoReady = { uri -> acceptSelectedVideo(uri, "camera"); cameraStudioOpen = false },
            onClose = { cameraStudioOpen = false }
        )
        return
    }
    Column(
        Modifier.fillMaxSize().then(
            if (selected == null) Modifier else Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (selected == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopEnd
            ) {
                Column(
                modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                Text("वीडियो चुनें", style = MaterialTheme.typography.titleLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(width = 136.dp, height = 116.dp)
                            .clickable(enabled = !uploading && !voiceRecording) {
                                showMediaSourceMenu = false
                                cameraStudioOpen = true
                            },
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 14.dp,
                        tonalElevation = 8.dp
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("📷", fontSize = 34.sp)
                            Text("Camera", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Surface(
                        modifier = Modifier.size(width = 136.dp, height = 116.dp)
                            .clickable(enabled = !uploading && !voiceRecording) {
                                showMediaSourceMenu = false
                                picker.launch(arrayOf("video/*"))
                            },
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 14.dp,
                        tonalElevation = 8.dp
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("🖼️", fontSize = 34.sp)
                            Text("Gallery", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            }
        } else {
        if (selected != null && videoInfoExpanded) {
                Card(Modifier.fillMaxWidth()) {
                    Text(videoInfoDetails, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (previewPlayer != null) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = {
                        showMusicSearch = !showMusicSearch
                        if (!showMusicSearch) musicSearchQuery = ""
                        else {
                            val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
                            val granted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
                            hasAudioLibraryPermission = granted
                            if (!granted) audioPermissionLauncher.launch(permission)
                        }
                    }, enabled = !uploading) {
                        Text(if (musicUri == null) "♫  Add Music" else "♫  Change Music")
                    }
                    if (musicUri != null) {
                        Text("Music selected", modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (showMusicSearch) {
                    OutlinedTextField(
                        value = musicSearchQuery,
                        onValueChange = { musicSearchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("गाना खोजें") },
                        placeholder = { Text("Song या artist का नाम लिखें") },
                    
    colors = newStarTextFieldColors(),)
                    Text(audioLibraryMessage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val filteredMusic = deviceMusic.filter { it.first.contains(musicSearchQuery, true) || it.second.contains(musicSearchQuery, true) }
                    if (filteredMusic.isNotEmpty()) {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 176.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            items(filteredMusic, key = { it.third.toString() }) { track ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        musicUri = track.third
                                        showMusicSearch = false
                                        audioStatus = "‘${track.first}’ चुना गया। Play दबाकर Preview सुनें।"
                                    }.padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("♫", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(track.first, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                                        Text(track.second.ifBlank { "Unknown artist" }, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    } else if (hasAudioLibraryPermission && musicSearchQuery.isNotBlank()) {
                        Text("इस नाम का गाना नहीं मिला।", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { musicPicker.launch(arrayOf("audio/*")) }) { Text("Browse Files") }
                }
            }
            Box(Modifier.fillMaxWidth().height(240.dp).onSizeChanged { previewTextSize = it }) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            player = previewPlayer
                            useController = true
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    update = { it.player = previewPlayer }
                )
                TextButton(
                    onClick = { showUploadMenu = !showUploadMenu },
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp),
                    enabled = !uploading
                ) {
                    Text("⋮", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.headlineMedium)
                }
                if (showUploadMenu) {
                    Column(
                        modifier = Modifier.align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(54.dp)
                            .verticalScroll(rememberScrollState())
                            .background(androidx.compose.ui.graphics.Color.Transparent)
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { editing = !editing }) { Text("✂", color = androidx.compose.ui.graphics.Color.White, fontSize = 22.sp) }
                        IconButton(onClick = {
                            if (videoInfoExpanded) videoInfoExpanded = false else inspectSelectedVideo(selected!!)
                        }) { Text("ⓘ", color = androidx.compose.ui.graphics.Color.White, fontSize = 22.sp) }
                        IconButton(onClick = { rotationDegrees = (rotationDegrees + 270) % 360 }) { Text("↶", color = androidx.compose.ui.graphics.Color.White, fontSize = 22.sp) }
                        IconButton(onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }) { Text("↷", color = androidx.compose.ui.graphics.Color.White, fontSize = 22.sp) }
                        IconButton(onClick = { muteOriginalAudio = !muteOriginalAudio }) { Text(if (muteOriginalAudio) "🔇" else "🔊", fontSize = 20.sp) }
                        IconButton(onClick = { centerCrop = !centerCrop }) { Text("▣", color = androidx.compose.ui.graphics.Color.White, fontSize = 22.sp) }
                        IconButton(onClick = { exportSpeed = when (exportSpeed) { 0.5f -> 1f; 1f -> 1.5f; 1.5f -> 2f; else -> 0.5f } }) {
                            Text("${exportSpeed}x", color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp)
                        }
                        IconButton(onClick = {
                            showUploadMenu = false
                            showMusicSearch = true
                            val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
                            val granted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
                            hasAudioLibraryPermission = granted
                            if (!granted) audioPermissionLauncher.launch(permission)
                        }) { Text("♫", color = androidx.compose.ui.graphics.Color.White, fontSize = 22.sp) }
                        IconButton(onClick = { advancedUploadSettingsOpen = !advancedUploadSettingsOpen }) { Text("⚙", color = androidx.compose.ui.graphics.Color.White, fontSize = 22.sp) }
                        IconButton(onClick = { showUploadMenu = false }) { Text("✓", color = androidx.compose.ui.graphics.Color.White, fontSize = 22.sp) }
                    }
                }
                val subtitleStartMsForPreview = subtitleStartSeconds.toLongOrNull()?.times(1000L)
                val subtitleEndMsForPreview = subtitleEndSeconds.toLongOrNull()?.times(1000L)
                val subtitleVisible = subtitleStartMsForPreview != null && subtitleEndMsForPreview != null && previewPositionMs in subtitleStartMsForPreview..subtitleEndMsForPreview && subtitleEndMsForPreview > subtitleStartMsForPreview
                if (editing && overlayText.isNotBlank() && subtitleVisible) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center)
                            .offset { IntOffset((overlayTextX * previewTextSize.width / 2f).toInt(), (overlayTextY * previewTextSize.height / 2f).toInt()) }
                            .pointerInput(previewTextSize) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    if (previewTextSize.width > 0 && previewTextSize.height > 0) {
                                        overlayTextX = (overlayTextX + dragAmount.x / (previewTextSize.width / 2f)).coerceIn(-0.85f, 0.85f)
                                        overlayTextY = (overlayTextY + dragAmount.y / (previewTextSize.height / 2f)).coerceIn(-0.85f, 0.85f)
                                        overlayTextPosition = "custom"
                                    }
                                }
                            },
                        color = androidx.compose.ui.graphics.Color(android.graphics.Color.argb(170, 0, 0, 0)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            overlayText,
                            color = androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(overlayTextColor)),
                            fontSize = overlayTextSize.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            maxLines = 2
                        )
                    }
                }
            }
        if (editing && selected != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Video Editor · $sourceDurationSeconds sec", style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { editing = false }) { Text("Close") }
            }
            OutlinedTextField(value = splitAtSeconds, onValueChange = { splitAtSeconds = it.filter(Char::isDigit) }, modifier = Modifier.fillMaxWidth(), label = { Text("Split point (seconds)") }, singleLine = true, enabled = !uploading,
    colors = newStarTextFieldColors(),)
            Button(enabled = !uploading && !voiceRecording && selected != null, onClick = {
                val input = selected ?: return@Button
                val start = trimStartSeconds.toLongOrNull()
                val end = trimEndSeconds.toLongOrNull()
                val split = splitAtSeconds.toLongOrNull()
                if (start == null || end == null || split == null || split <= start || split >= end || start < 0 || end > sourceDurationSeconds) {
                    status = "Split point, Trim start और Trim end के बीच होना चाहिए।"
                    return@Button
                }
                val splitSubtitleStart = subtitleStartSeconds.toIntOrNull()
                val splitSubtitleEnd = subtitleEndSeconds.toIntOrNull()
                if (overlayText.isNotBlank() && (splitSubtitleStart == null || splitSubtitleEnd == null || splitSubtitleStart < 0 || splitSubtitleEnd <= splitSubtitleStart || splitSubtitleEnd > sourceDurationSeconds)) {
                    status = "Split से पहले Subtitle Start और End का समय सही रखें।"
                    return@Button
                }
                uploading = true
                editingProgress = 0
                status = "दोनों वीडियो segments export हो रहे हैं…"
                scope.launch {
                    val created = mutableListOf<java.io.File>()
                    try {
                        val firstSubtitleWindow = NativeVideoEditorPolicy.subtitleWindow(
                            splitSubtitleStart ?: 0, splitSubtitleEnd ?: sourceDurationSeconds,
                            start * 1000L, split * 1000L
                        )
                        val first = NativeVideoEditor.export(
                            context, input, start * 1000L, split * 1000L, rotationDegrees,
                            muteOriginalAudio, selectedFilter, centerCrop, exportSpeed, overlayText,
                            textSizePx = overlayTextSize, textColorHex = overlayTextColor, textPosition = overlayTextPosition,
                            textPositionX = overlayTextX, textPositionY = overlayTextY,
                            subtitleStartMs = firstSubtitleWindow?.first ?: 0L,
                            subtitleEndMs = firstSubtitleWindow?.second ?: 0L,
                            sourceVolume = originalAudioVolume,
                            onProgress = { value -> editingProgress = (value / 2).coerceIn(0, 49) }
                        )
                        created.add(first)
                        val secondSubtitleWindow = NativeVideoEditorPolicy.subtitleWindow(
                            splitSubtitleStart ?: 0, splitSubtitleEnd ?: sourceDurationSeconds,
                            split * 1000L, end * 1000L
                        )
                        val second = NativeVideoEditor.export(
                            context, input, split * 1000L, end * 1000L, rotationDegrees,
                            muteOriginalAudio, selectedFilter, centerCrop, exportSpeed, overlayText,
                            textSizePx = overlayTextSize, textColorHex = overlayTextColor, textPosition = overlayTextPosition,
                            textPositionX = overlayTextX, textPositionY = overlayTextY,
                            subtitleStartMs = secondSubtitleWindow?.first ?: 0L,
                            subtitleEndMs = secondSubtitleWindow?.second ?: 0L,
                            sourceVolume = originalAudioVolume,
                            onProgress = { value -> editingProgress = (50 + value / 2).coerceIn(50, 99) }
                        )
                        created.add(second)
                        val previousSelection = input
                        splitParts = created.map { Uri.fromFile(it) }
                        selected = splitParts.first()
                        if (previousSelection != selected) deleteNativeEditorTemp(context, previousSelection)
                        editing = false
                        editingProgress = 100
                        val meta = MediaMetadataRetriever()
                        try {
                            meta.setDataSource(first.absolutePath)
                            sourceDurationSeconds = ((meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L).toInt()
                            sourceWidth = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: sourceWidth
                            sourceHeight = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: sourceHeight
                        } finally { meta.release() }
                        status = "दोनों clips तैयार हैं। नीचे Clip 1 या Clip 2 चुनकर अलग-अलग Publish करें।"
                    } catch (e: Exception) {
                        created.forEach { it.delete() }
                        splitParts = emptyList()
                        status = e.message ?: "Video split असफल हुआ।"
                    } finally { uploading = false }
                }
            }) { Text("Split into 2 clips") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = trimStartSeconds, onValueChange = { trimStartSeconds = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("Trim start (sec)") }, singleLine = true, enabled = !uploading,
    colors = newStarTextFieldColors(),)
                OutlinedTextField(value = trimEndSeconds, onValueChange = { trimEndSeconds = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("Trim end (sec)") }, singleLine = true, enabled = !uploading,
    colors = newStarTextFieldColors(),)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { rotationDegrees = (rotationDegrees + 270) % 360 }, enabled = !uploading) { Text("Rotate left") }
                OutlinedButton(onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }, enabled = !uploading) { Text("Rotate right") }
                FilterChip(selected = muteOriginalAudio, onClick = { muteOriginalAudio = !muteOriginalAudio }, enabled = !uploading, label = { Text(if (muteOriginalAudio) "Original audio muted" else "Keep original audio") })
                FilterChip(selected = centerCrop, onClick = { centerCrop = !centerCrop }, enabled = !uploading, label = { Text(if (centerCrop) "Center crop on" else "Center crop off") })
                OutlinedButton(onClick = {
                    trimStartSeconds = "0"
                    trimEndSeconds = sourceDurationSeconds.toString()
                    splitAtSeconds = ""
                    rotationDegrees = 0
                    muteOriginalAudio = false
                    selectedFilter = "none"
                    centerCrop = false
                    exportSpeed = 1f
                    originalAudioVolume = 1f
                    overlayText = ""
                    subtitleStartSeconds = "0"
                    subtitleEndSeconds = sourceDurationSeconds.toString()
                    overlayTextSize = 24
                    overlayTextColor = "#FFFFFF"
                    overlayTextPosition = "center"
                    overlayTextX = 0f
                    overlayTextY = 0f
                    status = "Editor settings reset हो गईं।"
                }, enabled = !uploading) { Text("Reset") }
            }
            Text("Export speed", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.5f, 1f, 1.5f, 2f).forEach { speed ->
                    FilterChip(selected = exportSpeed == speed, onClick = { exportSpeed = speed }, enabled = !uploading, label = { Text("${speed}x") })
                }
            }
            Text("Original Video Volume · ${(originalAudioVolume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
            Slider(value = originalAudioVolume, onValueChange = { originalAudioVolume = it }, enabled = !uploading && !muteOriginalAudio)
            Text("Audio & Music Preview", style = MaterialTheme.typography.titleMedium)
            Text("Apply edits पर चुना हुआ Music और Voiceover, video audio के साथ final MP4 में mix होंगे। Music पूरे वीडियो में loop होगा।", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { musicPicker.launch(arrayOf("audio/*")) }, enabled = !uploading, modifier = Modifier.weight(1f)) {
                    Text(if (musicUri == null) "Select Music" else "Change Music")
                }
                Button(
                    onClick = {
                        val player = musicPlayer
                        if (player == null) audioStatus = "पहले audio file चुनें।"
                        else if (player.isPlaying) { player.pause(); audioStatus = "Music Preview paused." }
                        else { player.play(); audioStatus = "Music Preview चल रहा है।" }
                    },
                    enabled = musicPlayer != null && !uploading,
                    modifier = Modifier.weight(1f)
                ) { Text(if (musicPlayer?.isPlaying == true) "Pause Music" else "Play Music") }
            }
            Text("Background Music Volume · ${(musicVolume * 100).toInt()}%")
            Slider(value = musicVolume, onValueChange = { musicVolume = it }, enabled = musicPlayer != null && !uploading)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            microphonePermission.launch(android.Manifest.permission.RECORD_AUDIO)
                        } else {
                            try {
                                val file = File(context.cacheDir, "newstar-voiceover-${System.currentTimeMillis()}.m4a")
                                val recorder = MediaRecorder()
                                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                                recorder.setAudioEncodingBitRate(128000)
                                recorder.setAudioSamplingRate(44100)
                                recorder.setOutputFile(file.absolutePath)
                                recorder.prepare()
                                musicPlayer?.pause()
                                previewPlayer?.pause()
                                recorder.start()
                                voiceRecorder = recorder
                                voiceRecordingFile = file
                                voiceRecording = true
                                voiceoverFile?.delete()
                                voiceoverFile = null
                                audioStatus = "Voice recording चालू है। Stop Voice दबाएँ।"
                            } catch (e: Exception) {
                                voiceRecorder?.let { runCatching { it.release() } }
                                voiceRecorder = null
                                voiceRecordingFile?.delete()
                                voiceRecordingFile = null
                                voiceRecording = false
                                audioStatus = e.message ?: "Voice recording शुरू नहीं हो सकी।"
                            }
                        }
                    },
                    enabled = !voiceRecording && !uploading,
                    modifier = Modifier.weight(1f)
                ) { Text("Start Voice") }
                OutlinedButton(
                    onClick = {
                        val recorder = voiceRecorder
                        val file = voiceRecordingFile
                        if (recorder == null || file == null || !voiceRecording) {
                            audioStatus = "अभी Voice recording चालू नहीं है।"
                        } else {
                            try {
                                recorder.stop()
                                recorder.reset()
                                recorder.release()
                                voiceRecorder = null
                                voiceRecordingFile = null
                                voiceRecording = false
                                voiceoverFile = file
                                audioStatus = "Voice recording तैयार है। Play Voice दबाकर सुनें।"
                            } catch (e: Exception) {
                                runCatching { recorder.reset() }
                                runCatching { recorder.release() }
                                voiceRecorder = null
                                voiceRecordingFile?.delete()
                                voiceRecordingFile = null
                                voiceRecording = false
                                audioStatus = e.message ?: "Voice recording save नहीं हो सकी।"
                            }
                        }
                    },
                    enabled = voiceRecording && !uploading,
                    modifier = Modifier.weight(1f)
                ) { Text("Stop Voice") }
            }
            if (voiceoverFile != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val player = voicePlayer
                            if (player != null) {
                                if (player.isPlaying) { player.pause(); audioStatus = "Voice Preview paused." }
                                else { player.play(); audioStatus = "Voice Preview चल रहा है।" }
                            }
                        },
                        enabled = !uploading,
                        modifier = Modifier.weight(1f)
                    ) { Text(if (voicePlayer?.isPlaying == true) "Pause Voice" else "Play Voice") }
                    OutlinedButton(
                        onClick = {
                            voicePlayer?.pause()
                            voiceoverFile?.delete()
                            voiceoverFile = null
                            audioStatus = "Voice recording हटाई गई।"
                        },
                        enabled = !uploading,
                        modifier = Modifier.weight(1f)
                    ) { Text("Delete Voice") }
                }
                Text("Voice Volume · ${(voiceVolume * 100).toInt()}%")
                Slider(value = voiceVolume, onValueChange = { voiceVolume = it }, enabled = !uploading)
            }
            Text(audioStatus, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = overlayText,
                onValueChange = { overlayText = it.take(100) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Video text overlay (optional)") },
                maxLines = 2,
                enabled = !uploading,
            
    colors = newStarTextFieldColors(),)
            Text("Subtitle Timing · preview और exported MP4 में समय लागू होगा", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = subtitleStartSeconds,
                    onValueChange = { subtitleStartSeconds = it.filter(Char::isDigit).take(6) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Show from (sec)") },
                    singleLine = true,
                    enabled = !uploading && overlayText.isNotBlank(),
                
    colors = newStarTextFieldColors(),)
                OutlinedTextField(
                    value = subtitleEndSeconds,
                    onValueChange = { subtitleEndSeconds = it.filter(Char::isDigit).take(6) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Hide at (sec)") },
                    singleLine = true,
                    enabled = !uploading && overlayText.isNotBlank(),
                
    colors = newStarTextFieldColors(),)
            }
            Text("Subtitle preview: ${previewPositionMs / 1000f}s · समय चुने हुए source video के अनुसार है।", style = MaterialTheme.typography.bodySmall)
            Text("Text Size · $overlayTextSize px", style = MaterialTheme.typography.labelLarge)
            Slider(value = overlayTextSize.toFloat(), onValueChange = { overlayTextSize = it.toInt().coerceIn(14, 70) }, valueRange = 14f..70f, enabled = !uploading && overlayText.isNotBlank())
            Text("Text Color", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#25F4EE" to "Cyan", "#FF4D8D" to "Pink").forEach { (hex, label) ->
                    FilterChip(selected = overlayTextColor == hex, onClick = { overlayTextColor = hex }, enabled = !uploading, label = { Text(label) })
                }
            }
            Text("Text Position · preview text को drag करके कहीं भी रखें", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("top" to "Top", "center" to "Center", "bottom" to "Bottom").forEach { (value, label) ->
                    FilterChip(selected = overlayTextPosition == value, onClick = { overlayTextPosition = value; overlayTextY = NativeVideoEditorPolicy.textPositionAnchorY(value); overlayTextX = 0f }, enabled = !uploading, label = { Text(label) })
                }
            }
            Text("Color filter", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedFilter == "none", onClick = { selectedFilter = "none" }, enabled = !uploading, label = { Text("Original") })
                FilterChip(selected = selectedFilter == "grayscale", onClick = { selectedFilter = "grayscale" }, enabled = !uploading, label = { Text("Grayscale") })
                FilterChip(selected = selectedFilter == "inverted", onClick = { selectedFilter = "inverted" }, enabled = !uploading, label = { Text("Inverted") })
            }
            if (uploading && status.contains("edit/export")) {
                LinearProgressIndicator(progress = { editingProgress / 100f }, modifier = Modifier.fillMaxWidth())
                Text("Export $editingProgress%")
            }
            Button(enabled = !uploading && !voiceRecording, onClick = {
                val input = selected ?: return@Button
                val start = trimStartSeconds.toLongOrNull()
                val end = trimEndSeconds.toLongOrNull()
                if (start == null || end == null || start < 0 || end > sourceDurationSeconds || end <= start) {
                    status = "Trim समय सही रखें: Start 0 से शुरू हो और End, Start से बड़ा तथा वीडियो अवधि के अंदर हो।"
                    return@Button
                }
                val subtitleStart = subtitleStartSeconds.toIntOrNull()
                val subtitleEnd = subtitleEndSeconds.toIntOrNull()
                if (overlayText.isNotBlank() && (subtitleStart == null || subtitleEnd == null || subtitleStart < 0 || subtitleEnd <= subtitleStart || subtitleEnd > sourceDurationSeconds)) {
                    status = "Subtitle का समय सही रखें: Start, End से छोटा हो और दोनों वीडियो की अवधि के अंदर हों।"
                    return@Button
                }
                val subtitleWindow = if (overlayText.isNotBlank()) NativeVideoEditorPolicy.subtitleWindow(subtitleStart ?: 0, subtitleEnd ?: sourceDurationSeconds, start * 1000L, end * 1000L) else null
                uploading = true
                editingProgress = 0
                status = "वीडियो edit/export हो रहा है…"
                scope.launch {
                    try {
                        val output = NativeVideoEditor.export(
                            context, input, start * 1000L, end * 1000L, rotationDegrees,
                            muteOriginalAudio, selectedFilter, centerCrop, exportSpeed, overlayText,
                            textSizePx = overlayTextSize, textColorHex = overlayTextColor, textPosition = overlayTextPosition,
                            textPositionX = overlayTextX, textPositionY = overlayTextY,
                            subtitleStartMs = subtitleWindow?.first ?: 0L,
                            subtitleEndMs = subtitleWindow?.second ?: 0L,
                            sourceVolume = originalAudioVolume,
                            musicUri = musicUri, voiceoverFile = voiceoverFile,
                            musicVolume = musicVolume, voiceVolume = voiceVolume,
                            onProgress = { value -> editingProgress = value }
                        )
                        val previousSelection = input
                        selected = Uri.fromFile(output)
                        videoInfoExpanded = false
                        if (previousSelection != selected) deleteNativeEditorTemp(context, previousSelection)
                        val editedMetadata = MediaMetadataRetriever()
                        try {
                            editedMetadata.setDataSource(output.absolutePath)
                            sourceDurationSeconds = ((editedMetadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L).toInt()
                            sourceWidth = editedMetadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: sourceWidth
                            sourceHeight = editedMetadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: sourceHeight
                        } finally {
                            editedMetadata.release()
                        }
                        trimStartSeconds = "0"
                        trimEndSeconds = sourceDurationSeconds.toString()
                        splitAtSeconds = ""
                        rotationDegrees = 0
                        muteOriginalAudio = false
                        originalAudioVolume = 1f
                        exportSpeed = 1f
                        overlayText = ""
                        subtitleStartSeconds = "0"
                        subtitleEndSeconds = sourceDurationSeconds.toString()
                        editing = false
                        editingProgress = 100
                        val mixedAudio = musicUri != null || voiceoverFile != null
                        if (mixedAudio) {
                            musicPlayer?.pause()
                            voicePlayer?.pause()
                            musicUri = null
                            voiceoverFile = null
                            audioStatus = "Music और Voiceover final video में mix हो गए।"
                        }
                        status = "Edited video तैयार है। अब Publish दबाएँ।"
                    } catch (e: Exception) { status = e.message ?: "Video editing असफल हुई।" }
                    finally { uploading = false }
                }
            }) { Text("Apply edits and save") }
        }
        if (splitParts.isNotEmpty()) {
            Text("Split clips · एक बार में चुनी हुई clip Publish होगी।", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                splitParts.forEachIndexed { index, part ->
                    OutlinedButton(enabled = !uploading, onClick = {
                        selected = part
                        val meta = MediaMetadataRetriever()
                        try {
                            meta.setDataSource(part.path!!)
                            sourceDurationSeconds = ((meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L).toInt()
                            sourceWidth = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: sourceWidth
                            sourceHeight = meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: sourceHeight
                        } finally { meta.release() }
                        status = "Clip ${index + 1} चुनी गई। Publish दबाएँ।"
                    }) { Text("Clip ${index + 1}") }
                }
            }
        }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") },
    colors = newStarTextFieldColors(),)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Hashtags और Description", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = hashtags,
                    onValueChange = { hashtags = it.take(1000) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Hashtags") },
                    placeholder = { Text("#NewStar, #Creator, #Video") },
                    supportingText = { Text("Comma या space से अलग करें · अधिकतम 30 hashtags") },
                    enabled = !uploading,
                
    colors = newStarTextFieldColors(),)
                OutlinedTextField(
                    description, { description = it }, Modifier.fillMaxWidth(),
                    label = { Text("Description") }, minLines = 3, enabled = !uploading,
                
    colors = newStarTextFieldColors(),)
            }
        }
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { showCategoryMenu = true }, enabled = !uploading, modifier = Modifier.fillMaxWidth()) {
                Text("▦  Category")
            }
            DropdownMenu(expanded = showCategoryMenu, onDismissRequest = { showCategoryMenu = false }) {
                if (categoryOptions.isEmpty()) {
                    DropdownMenuItem(text = { Text("अभी Category सूची configure नहीं है") }, onClick = { showCategoryMenu = false }, enabled = false)
                } else {
                    categoryOptions.forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = { category = option; showCategoryMenu = false })
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { showAudienceMenu = true }, enabled = !uploading, modifier = Modifier.fillMaxWidth()) {
                Text("♙  Audience")
            }
            DropdownMenu(expanded = showAudienceMenu, onDismissRequest = { showAudienceMenu = false }) {
                listOf("kids" to "बच्चों के लिए है", "adult" to "18+ के लिए है", "under18" to "18 से कम के लिए है", "all" to "दोनों के लिए है").forEach { (value, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { audienceType = value; showAudienceMenu = false }, enabled = !uploading)
                }
            }
        }
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { showVisibilityMenu = true }, enabled = !uploading, modifier = Modifier.fillMaxWidth()) {
                Text("◉  Visibility")
            }
            DropdownMenu(expanded = showVisibilityMenu, onDismissRequest = { showVisibilityMenu = false }) {
                listOf("public" to "Public", "private" to "Private", "unlisted" to "Unlisted").forEach { (value, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { visibility = value; showVisibilityMenu = false }, enabled = !uploading)
                }
            }
        }
        Text("Video Location · जगह खोजें", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = locationQuery,
            onValueChange = {
                locationQuery = it.take(160)
                if (selectedLocation?.optString("name") != it.trim()) selectedLocation = null
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("City, region या country") },
            singleLine = true,
            enabled = !uploading,
        
    colors = newStarTextFieldColors(),)
        if (locationResults.isNotEmpty()) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                locationResults.forEach { feature ->
                    OutlinedButton(
                        onClick = {
                            selectedLocation = feature
                            locationQuery = feature.optString("name")
                            locationResults = emptyList()
                            locationSearchMessage = "✓ चुनी गई लोकेशन: ${feature.optString("name")}"
                        },
                        enabled = !uploading,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(feature.optString("name"), modifier = Modifier.fillMaxWidth()) }
                }
            }
        } else {
            Text(locationSearchMessage, style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(affiliateLink, { affiliateLink = it.take(1000) }, Modifier.fillMaxWidth(),
            label = { Text("Affiliate Program link (optional)") }, singleLine = true, enabled = !uploading,
    colors = newStarTextFieldColors(),)
        if (advancedUploadSettingsOpen) {
            Text("Advanced Settings", style = MaterialTheme.typography.titleMedium)
            Text("Location Visibility", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = locationVisibility == "public", onClick = { locationVisibility = "public" },
                    enabled = !uploading, label = { Text("Public location") })
                FilterChip(selected = locationVisibility == "hidden", onClick = { locationVisibility = "hidden" },
                    enabled = !uploading, label = { Text("Hide exact location") })
            }
            Text("Media Type", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("video" to "Video", "movie" to "Film", "music" to "Music", "story" to "Story").forEach { (value, label) ->
                    FilterChip(selected = mediaKind == value, onClick = { mediaKind = value }, enabled = !uploading, label = { Text(label) })
                }
            }
        }
        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        Text("$progress%")
        Button(enabled = selected != null && !uploading && activeUploadWork == null && !voiceRecording, onClick = {
            val uri = selected ?: return@Button
            if (editing) {
                status = "पहले ⚙ Editor में बदलाव Apply edits and save करें, फिर Publish करें।"
                return@Button
            }
            try {
                val selectedMusic = musicUri
                val selectedVoice = voiceoverFile
                if (selectedMusic != null || selectedVoice != null) {
                    uploading = true
                    editingProgress = 0
                    status = "Add Music / Voiceover वीडियो में जोड़ा जा रहा है…"
                    scope.launch {
                        try {
                            val output = NativeVideoEditor.export(
                                context, uri, 0L, sourceDurationSeconds * 1000L, 0,
                                false, "none", false, 1f, "",
                                textSizePx = overlayTextSize,
                                textColorHex = overlayTextColor,
                                textPosition = "center",
                                textPositionX = 0f,
                                textPositionY = 0f,
                                subtitleStartMs = 0L,
                                subtitleEndMs = 0L,
                                sourceVolume = 1f,
                                musicUri = selectedMusic,
                                voiceoverFile = selectedVoice,
                                musicVolume = musicVolume,
                                voiceVolume = voiceVolume,
                                onProgress = { value ->
                                    editingProgress = value.coerceIn(0, 100)
                                    status = "Audio mix तैयार हो रहा है: $editingProgress%"
                                }
                            )
                            val preparedUri = Uri.fromFile(output)
                            selected = preparedUri
                            musicPlayer?.pause()
                            voicePlayer?.pause()
                            musicUri = null
                            voiceoverFile = null
                            enqueueVideoUpload(preparedUri)
                        } catch (error: Exception) {
                            uploading = false
                            status = error.message ?: "Music mix या upload शुरू नहीं हो सका।"
                        }
                    }
                } else {
                    enqueueVideoUpload(uri)
                }
            } catch (error: Exception) {
                uploading = false
                status = error.message ?: "Background upload शुरू नहीं हो सका।"
            }
        }) { Text(if (uploading) "Uploading in background…" else if (hasRecoverableUpload) "Resume Upload" else "Publish Video") }
        if (activeUploadWork != null) {
            TextButton(onClick = { NativeVideoUploadWork.cancel(context, session.userId) }) {
                Text("Cancel background upload")
            }
        }
        if (hasRecoverableUpload && !uploading) {
            TextButton(onClick = {
                NativeUploadDraftStore.clear(context, session.userId)
                deleteNativeEditorTemp(context, selected)
                selected = null
                hasRecoverableUpload = false
                progress = 0
                status = "Saved upload हटाया गया। आप नया वीडियो चुन सकते हैं।"
            }) { Text("Discard saved upload") }
        }
        Text(status, color = if (status.contains("असफल") || status.contains("Error")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        }
    }
}

private fun stableConversationId(first: String, second: String): String {
    val pair = listOf(first, second).sorted().joinToString(":")
    val digest = MessageDigest.getInstance("SHA-256").digest(("new-star-dm:" + pair).toByteArray(Charsets.UTF_8))
    val hex = digest.take(16).joinToString("") { "%02x".format(it) }
    return hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-5" +
        hex.substring(13, 16) + "-a" + hex.substring(17, 20) + "-" + hex.substring(20, 32)
}

@OptIn(UnstableApi::class)
internal object NativeVideoEditor {
    private fun audioEffects(volume: Float): Effects {
        require(volume in 0f..1f) { "Audio volume 0 से 100% के बीच होना चाहिए।" }
        val channelMixer = ChannelMixingAudioProcessor()
        for (channels in 1..6) {
            channelMixer.putChannelMixingMatrix(
                ChannelMixingMatrix.createForConstantPower(channels, 2)
            )
        }
        val gain = GainProcessor(object : GainProcessor.GainProvider {
            override fun getGainFactorAtSamplePosition(samplePosition: Long, sampleRate: Int): Float = volume
            override fun isUnityUntil(samplePosition: Long, sampleRate: Int): Long =
                if (volume == 1f) C.TIME_END_OF_SOURCE else C.TIME_UNSET
        })
        return Effects(listOf(ToInt16PcmAudioProcessor(), channelMixer, gain), emptyList())
    }


    suspend fun remix(
        context: Context,
        input: Uri,
        musicUri: Uri?,
        voiceoverFile: File?,
        onProgress: (Int) -> Unit
    ): File {
        require(musicUri != null || (voiceoverFile?.isFile == true && voiceoverFile.length() > 0L)) {
            "Gallery audio चुनें या voice record करें।"
        }
        val durationMs = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                if (input.scheme == "http" || input.scheme == "https") {
                    retriever.setDataSource(input.toString(), emptyMap())
                } else {
                    retriever.setDataSource(context, input)
                }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?: error("Original video duration पढ़ी नहीं जा सकी।")
            } finally {
                retriever.release()
            }
        }
        require(durationMs > 0L) { "Original video की duration अमान्य है।" }
        return export(
            context = context,
            input = input,
            startMs = 0L,
            endMs = durationMs,
            rotation = 0,
            muteAudio = true,
            filter = "none",
            centerCrop = false,
            speed = 1f,
            overlayText = "",
            sourceVolume = 0f,
            musicUri = musicUri,
            voiceoverFile = voiceoverFile,
            musicVolume = 0.85f,
            voiceVolume = 1f,
            onProgress = onProgress
        )
    }

    suspend fun export(
        context: Context,
        input: Uri,
        startMs: Long,
        endMs: Long,
        rotation: Int,
        muteAudio: Boolean,
        filter: String,
        centerCrop: Boolean,
        speed: Float,
        overlayText: String,
        textSizePx: Int = 24,
        textColorHex: String = "#FFFFFF",
        textPosition: String = "center",
        textPositionX: Float = 0f,
        textPositionY: Float = 0f,
        subtitleStartMs: Long = 0L,
        subtitleEndMs: Long = Long.MAX_VALUE,
        sourceVolume: Float = 1f,
        musicUri: Uri? = null,
        voiceoverFile: File? = null,
        musicVolume: Float = 0.4f,
        voiceVolume: Float = 1f,
        onProgress: (Int) -> Unit
    ): File = suspendCancellableCoroutine { continuation ->
        val output = File(context.cacheDir, "newstar-edit-" + System.currentTimeMillis() + ".mp4")
        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startMs)
            .setEndPositionMs(endMs)
            .build()
        val mediaItem = MediaItem.Builder().setUri(input).setClippingConfiguration(clipping).build()
        val videoEffects = mutableListOf<androidx.media3.common.Effect>()
        if (rotation != 0) {
            videoEffects.add(ScaleAndRotateTransformation.Builder().setRotationDegrees(rotation.toFloat()).build())
        }
        if (centerCrop) videoEffects.add(Crop(-0.8f, 0.8f, -0.8f, 0.8f))
        when (filter) {
            "grayscale" -> videoEffects.add(RgbFilter.createGrayscaleFilter())
            "inverted" -> videoEffects.add(RgbFilter.createInvertedFilter())
            "none" -> Unit
            else -> error("Unsupported video filter.")
        }
        if (overlayText.isNotBlank() && subtitleEndMs > subtitleStartMs) {
            NativeVideoEditorPolicy.requireTextStyle(textSizePx, textColorHex, textPosition)
            NativeVideoEditorPolicy.requireTextCoordinates(textPositionX, textPositionY)
            val text = SpannableString(overlayText.trim().take(100))
            text.setSpan(ForegroundColorSpan(Color.parseColor(textColorHex)), 0, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(BackgroundColorSpan(Color.argb(170, 0, 0, 0)), 0, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(AbsoluteSizeSpan(textSizePx), 0, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            val overlaySettings = StaticOverlaySettings.Builder()
                .setBackgroundFrameAnchor(textPositionX, textPositionY)
                .setOverlayFrameAnchor(0f, 0f)
                .build()
            val timedTextOverlay = object : TextOverlay() {
                override fun getText(presentationTimeUs: Long): SpannableString {
                    val timeMs = presentationTimeUs / 1000L
                    if (timeMs in subtitleStartMs..subtitleEndMs) return text
                    return SpannableString(" ").apply {
                        setSpan(ForegroundColorSpan(Color.TRANSPARENT), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(BackgroundColorSpan(Color.TRANSPARENT), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(AbsoluteSizeSpan(1), 0, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }
            videoEffects.add(OverlayEffect(listOf(timedTextOverlay)))
        }
        NativeVideoEditorPolicy.requireSpeed(speed)
        val speedProvider = object : SpeedProvider {
            override fun getSpeed(timeUs: Long): Float = speed
            override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
        }
        val hasExternalAudio = musicUri != null || voiceoverFile != null
        NativeVideoEditorPolicy.requireSourceVolume(sourceVolume)
        val videoAudioEffects = if (muteAudio) emptyList() else audioEffects(sourceVolume).audioProcessors
        val editedVideo = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(videoAudioEffects, videoEffects))
            .setRemoveAudio(muteAudio)
            .setSpeed(speedProvider)
            .build()

        val composition = if (hasExternalAudio) {
            val sequences = mutableListOf<EditedMediaItemSequence>()
            sequences.add(EditedMediaItemSequence.withAudioAndVideoFrom(listOf(editedVideo)))
            musicUri?.let { uri ->
                val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                    .setEffects(audioEffects(musicVolume))
                    .build()
                sequences.add(
                    EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
                        .addItem(musicItem)
                        .setIsLooping(true)
                        .build()
                )
            }
            voiceoverFile?.let { file ->
                require(file.isFile && file.length() > 0L) { "Voice recording file उपलब्ध नहीं है। दोबारा रिकॉर्ड करें।" }
                val voiceItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(file)))
                    .setEffects(audioEffects(voiceVolume))
                    .build()
                sequences.add(
                    EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
                        .addItem(voiceItem)
                        .build()
                )
            }
            Composition.Builder(sequences).build()
        } else null

        val progressHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val progressHolder = androidx.media3.transformer.ProgressHolder()
        lateinit var progressPoll: Runnable
        val transformer = Transformer.Builder(context).addListener(object : Transformer.Listener {
            override fun onCompleted(compositionResult: Composition, exportResult: ExportResult) {
                progressHandler.removeCallbacks(progressPoll)
                if (continuation.isActive) {
                    onProgress(100)
                    continuation.resume(output)
                }
            }
            override fun onError(compositionResult: Composition, exportResult: ExportResult, exportException: ExportException) {
                progressHandler.removeCallbacks(progressPoll)
                output.delete()
                if (continuation.isActive) continuation.resumeWithException(exportException)
            }
        }).build()
        progressPoll = object : Runnable {
            override fun run() {
                if (!continuation.isActive) return
                try {
                    transformer.getProgress(progressHolder)
                    onProgress(progressHolder.progress.coerceIn(0, 99))
                } catch (_: Exception) { }
                if (continuation.isActive) progressHandler.postDelayed(this, 300L)
            }
        }
        continuation.invokeOnCancellation {
            progressHandler.removeCallbacks(progressPoll)
            try { transformer.cancel() } catch (_: Exception) { }
            output.delete()
        }
        try {
            if (composition != null) transformer.start(composition, output.absolutePath)
            else transformer.start(editedVideo, output.absolutePath)
            progressHandler.post(progressPoll)
        } catch (e: Exception) {
            progressHandler.removeCallbacks(progressPoll)
            output.delete()
            if (continuation.isActive) continuation.resumeWithException(e)
        }
    }
}
private object NativeUploadDraftStore {
    private const val PREFS = "newstar_native_upload_drafts"
    private const val KEY_ALIAS = "newstar_native_upload_draft_key"

    private fun encryptionKey(): java.security.Key {
        val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? java.security.Key)?.let { return it }
        val generator = javax.crypto.KeyGenerator.getInstance(
            android.security.keystore.KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        generator.init(
            android.security.keystore.KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                    android.security.keystore.KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun load(context: Context, userId: String): JSONObject? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(userId, null) ?: return null
        return try {
            val envelope = JSONObject(raw)
            val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
            val ciphertext = Base64.decode(envelope.getString("data"), Base64.NO_WRAP)
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                javax.crypto.Cipher.DECRYPT_MODE,
                encryptionKey(),
                javax.crypto.spec.GCMParameterSpec(128, iv)
            )
            JSONObject(String(cipher.doFinal(ciphertext), Charsets.UTF_8))
        } catch (_: Exception) {
            prefs.edit().remove(userId).commit()
            null
        }
    }

    fun save(context: Context, userId: String, draft: JSONObject) {
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, encryptionKey())
        val ciphertext = cipher.doFinal(draft.toString().toByteArray(Charsets.UTF_8))
        val envelope = JSONObject()
            .put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .toString()
        check(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(userId, envelope).commit()) {
            "Upload recovery state डिवाइस पर सुरक्षित नहीं हो सकी।"
        }
    }

    fun clear(context: Context, userId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(userId).commit()
    }
}

internal object NativeVideoUploader {
    suspend fun upload(
        context: Context, uri: Uri, session: NativeSession, title: String, description: String,
        tags: List<String>, category: String, visibility: String, audienceType: String, mediaKind: String, affiliateLink: String,
        location: JSONObject?, locationVisibility: String,
        onProgress: suspend (Int) -> Unit, onStatus: suspend (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val queriedSize = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        val descriptorSize = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
        val size = listOf(queriedSize, descriptorSize).firstOrNull { it > 0L } ?: -1L
        require(size > 0L) { "वीडियो फ़ाइल का आकार पढ़ा नहीं जा सका।" }

        val retriever = MediaMetadataRetriever()
        var thumbnailBytes: ByteArray? = null
        val (durationExact, width, height) = try {
            retriever.setDataSource(context, uri)
            val frame = runCatching {
                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }.getOrNull()
            if (frame != null) {
                val output = ByteArrayOutputStream()
                if (frame.compress(Bitmap.CompressFormat.JPEG, 88, output)) thumbnailBytes = output.toByteArray()
                frame.recycle()
            }
            Triple(
                (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?: throw IllegalArgumentException("वीडियो की अवधि पढ़ी नहीं जा सकी।")) / 1000.0,
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0,
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            )
        } finally {
            retriever.release()
        }
        val videoType = NativeVideoUploadPolicy.videoTypeForDuration(durationExact)
        val duration = kotlin.math.ceil(durationExact).toInt()
        require(width > 0 && height > 0) { "वीडियो metadata अमान्य है।" }
        val displayName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else "video.mp4"
        } ?: "video.mp4"
        val mimeType = context.contentResolver.getType(uri)?.takeIf { it.startsWith("video/") } ?: "video/mp4"

        val previousDraft = NativeUploadDraftStore.load(context, session.userId)
        val savedDraft = previousDraft?.takeIf {
            it.optString("provider") == "supabase" &&
                it.optString("uri") == uri.toString() &&
                it.optLong("size") == size &&
                it.optString("user_id") == session.userId
        }
        if (savedDraft == null) NativeUploadDraftStore.clear(context, session.userId)
        val extension = displayName.substringAfterLast('.', "mp4")
            .lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,8}")) } ?: "mp4"
        val storagePath = savedDraft?.optString("storage_path").orEmpty().ifBlank {
            "${session.userId}/videos/${java.util.UUID.randomUUID()}.$extension"
        }

        val tempDirectory = java.io.File(context.cacheDir, "new-star-video-upload").apply { mkdirs() }
        val tempFile = java.io.File(tempDirectory, "${java.util.UUID.randomUUID()}.$extension")
        try {
            withContext(Dispatchers.Main) { onStatus("वीडियो तैयार हो रहा है…") }
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "वीडियो फ़ाइल पढ़ी नहीं जा सकी।" }
                java.io.FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    var copied = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        copied += count
                        withContext(Dispatchers.Main) {
                            onProgress((copied * 10L / size).toInt().coerceIn(0, 10))
                        }
                    }
                    output.flush()
                    require(copied == size) { "चुनी गई वीडियो फ़ाइल पूरी पढ़ी नहीं जा सकी।" }
                }
            }
            val draft = savedDraft ?: JSONObject().apply {
                put("provider", "supabase")
                put("user_id", session.userId)
                put("uri", uri.toString())
                put("size", size)
                put("storage_path", storagePath)
            }
            draft.put("provider", "supabase")
            draft.put("storage_path", storagePath)
            NativeUploadDraftStore.save(context, session.userId, draft)

            withContext(Dispatchers.Main) { onStatus("Supabase Storage पर वीडियो अपलोड हो रहा है…") }
            val videoUrl = NativeSupabase.uploadVideoFile(
                storagePath, tempFile, session, mimeType
            ) { percent ->
                withContext(Dispatchers.Main) { onProgress(10 + (percent * 85 / 100)) }
            }

            val username = runCatching {
                val rows = NativeSupabase.get(
                    "/rest/v1/profiles?select=username&user_id=eq.${Uri.encode(session.userId)}&limit=1",
                    session
                )
                rows.optJSONObject(0)?.optString("username").orEmpty()
            }.getOrDefault("").ifBlank { session.email.substringBefore("@").ifBlank { "New Star Creator" } }
            val caption = listOf(title.trim(), description.trim()).filter { it.isNotBlank() }
                .joinToString("\n\n").ifBlank { "New Star Video" }
            val safeAffiliate = affiliateLink.trim().takeIf { it.isNotEmpty() }?.also {
                val parsed = java.net.URI(it)
                require(parsed.scheme == "https" && !parsed.host.isNullOrBlank()) {
                    "Affiliate link के लिए HTTPS URL जरूरी है।"
                }
            }
            require(visibility in setOf("public", "unlisted", "private")) { "Video privacy setting अमान्य है।" }
            require(audienceType in setOf("all", "kids", "adult", "under18")) { "Audience setting अमान्य है।" }
            require(mediaKind in setOf("video", "movie", "music", "story")) { "Media type अमान्य है।" }

            val thumbnailUrl = thumbnailBytes?.let { bytes ->
                runCatching {
                    NativeSupabase.uploadPublicObject(
                        "avatars",
                        "${session.userId}/video-thumbnails/${storagePath.substringAfterLast('/')}.jpg",
                        bytes,
                        "image/jpeg",
                        session,
                        upsert = true
                    )
                }.getOrNull()
            }
            val row = JSONObject().apply {
                put("user_id", session.userId)
                put("video_url", videoUrl)
                put("video_provider", "supabase")
                put("provider_video_id", storagePath)
                put("provider_status", "ready")
                put("processing_status", "published")
                if (thumbnailUrl != null) put("thumbnail_url", thumbnailUrl)
                put("caption", caption)
                put("tags", JSONArray(tags.distinct().take(30)))
                put("category", category.trim().ifBlank { "General" })
                put("username", username)
                put("likes_count", 0)
                put("views_count", 0)
                put("duration_seconds", duration)
                put("width", width)
                put("height", height)
                put("video_type", videoType)
                put("visibility", visibility)
                put("audience_type", audienceType)
                put("media_kind", mediaKind)
                put("affiliate_link", safeAffiliate)
                put("aspect_ratio_setting", "original")
                put("quality_preference", "original")
                put("source_quality", "${width}x$height")
                put("frame_fit", "contain")
                put("location_name", location?.optString("name")?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("location_latitude", location?.optDouble("latitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
                put("location_longitude", location?.optDouble("longitude")?.takeIf { it.isFinite() } ?: JSONObject.NULL)
                put("mapbox_place_id", location?.optString("id")?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("location_visibility", if (locationVisibility == "hidden") "hidden" else "public")
            }
            val savedRows = JSONArray(
                NativeSupabase.upsert(
                    "/rest/v1/videos?on_conflict=video_provider,provider_video_id",
                    row,
                    session
                )
            )
            val insertedId = savedRows.optJSONObject(0)?.optString("id").orEmpty()
            val videoId = if (insertedId.isNotBlank()) insertedId else {
                val existing = NativeSupabase.get(
                    "/rest/v1/videos?select=id&video_provider=eq.supabase" +
                        "&provider_video_id=eq.${Uri.encode(storagePath)}" +
                        "&user_id=eq.${Uri.encode(session.userId)}&limit=1",
                    session
                )
                existing.optJSONObject(0)?.optString("id").orEmpty()
            }
            require(videoId.isNotBlank()) { "Supabase upload पूरा हुआ, लेकिन वीडियो रिकॉर्ड सेव नहीं हुआ।" }
            draft.put("video_id", videoId)
            draft.put("upload_complete", true)
            NativeUploadDraftStore.save(context, session.userId, draft)
            withContext(Dispatchers.Main) {
                onProgress(100)
                onStatus("वीडियो Supabase Storage में अपलोड और प्रकाशित हो गया है।")
            }
        } finally {
            tempFile.delete()
        }
    }

    private fun readTusOffset(client: OkHttpClient, uploadUrl: URL, expectedSize: Long): Long {
        val request = Request.Builder().url(uploadUrl)
            .header("Tus-Resumable", "1.0.0")
            .head()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Cloudflare resume check failed (${response.code}).")
            }
            val serverLength = response.header("Upload-Length")?.toLongOrNull()
                ?: throw IllegalStateException("Cloudflare ने Upload-Length नहीं लौटाया।")
            require(serverLength == expectedSize) {
                "Cloudflare upload session का file size चुनी गई वीडियो से अलग है।"
            }
            val serverOffset = response.header("Upload-Offset")?.toLongOrNull()
                ?: throw IllegalStateException("Cloudflare ने resumable Upload-Offset नहीं लौटाया।")
            require(serverOffset in 0L..expectedSize) {
                "Cloudflare ने upload session का अमान्य offset लौटाया।"
            }
            return serverOffset
        }
    }

    private fun b64(value: String) = Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
}


@Composable
fun NativeGamingScreen(
    session: NativeSession,
    roomId: String?,
    onStart: (String) -> Unit,
    onStop: () -> Unit
) {
    val context = LocalContext.current
    val gamingViewModel: NativeGamingViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "native-gaming-${session.userId}",
        factory = remember(session.userId) { NativeGamingViewModel.Factory(session) }
    )
    val state by gamingViewModel.state.collectAsStateWithLifecycle()
    val guestCameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val cameraGranted = grants[android.Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (cameraGranted && state.guestRoomId.isNotBlank()) {
            val micGranted = grants[android.Manifest.permission.RECORD_AUDIO] == true ||
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
            gamingViewModel.startGuestPublisher(context, state.guestRoomId, micGranted)
        }
    }
    val guestPreview = remember(context, state.guestPublisherReady) {
        if (state.guestPublisherReady) SurfaceViewRenderer(context) else null
    }
    DisposableEffect(guestPreview, gamingViewModel) {
        guestPreview?.let(gamingViewModel::attachGuestPreview)
        onDispose {
            guestPreview?.let {
                gamingViewModel.detachGuestPreview(it)
                runCatching { it.release() }
            }
        }
    }

    DisposableEffect(context, gamingViewModel) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                gamingViewModel.updateStreamStatus(
                    status = intent?.getStringExtra("status").orEmpty(),
                    message = intent?.getStringExtra("message"),
                    micAvailable = if (intent?.hasExtra("mic_available") == true) intent.getBooleanExtra("mic_available", false) else null,
                    micEnabled = if (intent?.hasExtra("mic_enabled") == true) intent.getBooleanExtra("mic_enabled", false) else null
                )
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(GamingStreamService.STATUS), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            gamingViewModel.stopPolling()
            gamingViewModel.stopPkPolling()
            gamingViewModel.stopGuestPublisher()
        }
    }

    LaunchedEffect(roomId, state.streaming, state.pkStatus) {
        if (!roomId.isNullOrBlank() && state.streaming) {
            gamingViewModel.startPolling(roomId)
            if (state.pkStatus != "idle") gamingViewModel.startPkPolling(roomId)
        } else {
            gamingViewModel.stopPolling()
            gamingViewModel.stopPkPolling()
        }
    }

    DisposableEffect(session.userId, session.accessToken, gamingViewModel) {
        val invitationRealtime = NativeRealtimeMessages(
            accessToken = session.accessToken,
            userId = session.userId,
            onChange = {},
            onStatus = {},
            includeLiveInvites = true,
            onLiveInvite = { gamingViewModel.refreshInvitations() }
        )
        invitationRealtime.connect()
        onDispose { invitationRealtime.close() }
    }

    LaunchedEffect(session.userId) {
        gamingViewModel.refreshInvitations()
        while (true) {
            delay(60_000)
            gamingViewModel.refreshInvitations()
        }
    }

    LaunchedEffect(session.userId, state.guestRoomId) {
        val guestRoom = state.guestRoomId
        if (guestRoom.isNotBlank()) {
            gamingViewModel.refreshGuestSeat(guestRoom)
            while (true) {
                delay(4_000)
                gamingViewModel.refreshGuestSeat(guestRoom)
            }
        }
    }

    LaunchedEffect(roomId, state.streaming) {
        if (!roomId.isNullOrBlank() && state.streaming) {
            gamingViewModel.refreshMembers(roomId)
            while (true) {
                delay(5_000)
                gamingViewModel.refreshMembers(roomId)
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("New Star Gaming LIVE", style = MaterialTheme.typography.headlineSmall)
        Text("अपने Android फोन की स्क्रीन शेयर करके New Star पर Gaming LIVE शुरू करें। LIVE eligibility server पर जाँची जाएगी।")
        OutlinedTextField(
            value = state.title,
            onValueChange = gamingViewModel::setTitle,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Gaming room title") },
            enabled = !state.preparing && !state.streaming,
        
    colors = newStarTextFieldColors(),)
        Button(
            enabled = !state.preparing && !state.streaming && state.title.trim().isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                gamingViewModel.beginPreparing()
                onStart(state.title.trim())
            }
        ) { Text(if (state.preparing) "Preparing…" else "Start New Star Gaming LIVE") }

        if (!state.streaming || roomId.isNullOrBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("आने वाले LIVE invitations", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { gamingViewModel.refreshInvitations() }, enabled = !state.invitationsLoading) {
                            Text(if (state.invitationsLoading) "Loading…" else "Refresh")
                        }
                    }
                    if (state.invitationStatusMessage.isNotBlank()) {
                        Text(state.invitationStatusMessage, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.invitationError.isNotBlank()) {
                        Text(state.invitationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.invitations.isEmpty() && !state.invitationsLoading) {
                        Text("कोई pending LIVE invitation नहीं है।", style = MaterialTheme.typography.bodySmall)
                    }
                    state.invitations.forEach { invite ->
                        val inviteId = invite.optString("id")
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(invite.optString("inviter_name", "New Star Creator"), style = MaterialTheme.typography.titleSmall)
                            Text(invite.optString("room_title", "New Star LIVE"), style = MaterialTheme.typography.bodyMedium)
                            Text("Invitation सीमित समय के लिए मान्य है। स्वीकार करने पर host को guest-seat request मिलेगी।", style = MaterialTheme.typography.bodySmall)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = state.invitationBusyId.isBlank(),
                                    modifier = Modifier.weight(1f),
                                    onClick = { gamingViewModel.respondToCreatorInvite(inviteId, invite.optString("room_id"), true) }
                                ) { Text(if (state.invitationBusyId == inviteId) "Please wait…" else "Accept") }
                                OutlinedButton(
                                    enabled = state.invitationBusyId.isBlank(),
                                    modifier = Modifier.weight(1f),
                                    onClick = { gamingViewModel.respondToCreatorInvite(inviteId, invite.optString("room_id"), false) }
                                ) { Text("Decline") }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }

        if (state.guestRoomId.isNotBlank() && roomId.isNullOrBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("LIVE guest seat", style = MaterialTheme.typography.titleMedium)
                    Text("Seat status: ${state.guestSeatStatus.ifBlank { "checking" }}")
                    if (state.guestSeatStatus in setOf("not_member", "removed", "left")) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !state.guestSeatRequesting,
                            onClick = { gamingViewModel.requestGuestSeatAgain(state.guestRoomId) }
                        ) {
                            if (state.guestSeatRequesting) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Request LIVE seat again")
                            }
                        }
                    }
                    if (state.guestSeatNumber > 0) Text("Seat number: ${state.guestSeatNumber}")
                    Text(
                        "Camera: ${if (state.guestCameraAllowed) "allowed" else "waiting for host permission"} · Microphone: ${if (state.guestMicrophoneAllowed) "allowed" else "not allowed"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (state.guestPublisherError.isNotBlank()) {
                        Text(state.guestPublisherError, color = if (state.guestPublisherReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.guestPublisherReady && guestPreview != null) {
                        if (state.guestPublisherConnectionState == "FAILED" || state.guestPublisherConnectionState == "DISCONNECTED") {
                            Text(
                                if (state.guestPublisherConnectionState == "FAILED") "LIVE connection failed. Retry करने से नया SFU session बनेगा।" else "Network वापस आने की प्रतीक्षा करें; जरूरत हो तो Retry दबाएँ।",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !state.guestPublisherStarting,
                                onClick = {
                                    val micGranted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                    gamingViewModel.retryGuestPublisher(context, micGranted)
                                }
                            ) { Text(if (state.guestPublisherStarting) "Reconnecting…" else "Retry camera connection") }
                        }
                        AndroidView(
                            factory = { guestPreview ?: throw IllegalStateException("Guest preview unavailable") },
                            modifier = Modifier.fillMaxWidth().height(240.dp)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                enabled = !state.guestMediaUpdating,
                                onClick = { gamingViewModel.setGuestCameraEnabled(!state.guestPublisherCameraEnabled) }
                            ) { Text(if (state.guestPublisherCameraEnabled) "Turn camera off" else "Turn camera on") }
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                enabled = state.guestMicrophoneAllowed && state.guestPublisherMicAvailable && !state.guestMediaUpdating,
                                onClick = { gamingViewModel.setGuestMicrophoneEnabled(!state.guestPublisherMicEnabled) }
                            ) { Text(if (state.guestPublisherMicEnabled) "Mute mic" else "Unmute mic") }
                        }
                    } else if (state.guestSeatStatus == "admitted" && state.guestCameraAllowed) {
                        Button(
                            enabled = !state.guestPublisherStarting,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                guestCameraPermission.launch(
                                    arrayOf(android.Manifest.permission.CAMERA, android.Manifest.permission.RECORD_AUDIO)
                                )
                            }
                        ) { Text(if (state.guestPublisherStarting) "Connecting camera…" else "Join LIVE with camera") }
                    } else if (state.guestSeatStatus == "requested") {
                        Text("Host की approval का इंतज़ार करें।")
                    }
                    if (state.guestSeatStatus == "admitted") {
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { gamingViewModel.leaveGuestSeat(state.guestRoomId) }
                        ) { Text("Leave guest seat") }
                    }
                }
            }
        }

        if (state.streaming && state.actorRole == "host" && !roomId.isNullOrBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Gaming LIVE में creator invite करें", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = state.creatorQuery,
                        onValueChange = gamingViewModel::setCreatorQuery,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Username या creator name") },
                        singleLine = true,
                        enabled = !state.creatorSearching,
                    
    colors = newStarTextFieldColors(),)
                    Button(
                        onClick = { gamingViewModel.searchCreators() },
                        enabled = !state.creatorSearching && state.creatorQuery.trim().length >= 2,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (state.creatorSearching) "Searching…" else "Search creators") }
                    if (state.invitationError.isNotBlank()) {
                        Text(state.invitationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.invitationStatusMessage.isNotBlank()) {
                        Text(state.invitationStatusMessage, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    }
                    state.creatorSearchResults.forEach { creator ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(creator.displayName, style = MaterialTheme.typography.bodyMedium)
                                if (creator.username.isNotBlank()) Text("@" + creator.username, style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(
                                enabled = state.inviteSendingUserId.isBlank(),
                                onClick = { gamingViewModel.sendCreatorInvite(roomId, creator.userId) }
                            ) { Text(if (state.inviteSendingUserId == creator.userId) "Sending…" else "Invite") }
                        }
                    }
                }
            }
        }

        if (state.streaming && state.micAvailable) {
            OutlinedButton(
                onClick = {
                    context.startService(
                        Intent(context, GamingStreamService::class.java)
                            .setAction(GamingStreamService.SET_MIC)
                            .putExtra(GamingStreamService.MIC_ENABLED, !state.micEnabled)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (state.micEnabled) "Mute microphone" else "Unmute microphone") }
        }

        if (state.streaming && !roomId.isNullOrBlank()) {
            HorizontalDivider()
            Text("Gaming LIVE chat", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("like" to "👍", "heart" to "❤️", "clap" to "👏", "fire" to "🔥").forEach { (kind, emoji) ->
                    OutlinedButton(
                        enabled = !state.reactionBusy,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                        onClick = { gamingViewModel.sendReaction(roomId, kind) }
                    ) { Text("$emoji ${state.reactionCounts[kind] ?: 0}") }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.chatText,
                    onValueChange = gamingViewModel::setChatText,
                    modifier = Modifier.weight(1f),
                    label = { Text("Message (max 500)") },
                    enabled = !state.chatSending,
                    maxLines = 3,
                
    colors = newStarTextFieldColors(),)
                Button(
                    enabled = !state.chatSending && state.chatText.isNotBlank(),
                    onClick = { gamingViewModel.sendMessage(roomId) }
                ) { Text(if (state.chatSending) "…" else "Send") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (state.chatLoading) "Chat loading…" else "${state.chatMessages.size} messages")
                TextButton(onClick = { gamingViewModel.refreshChat(true) }) { Text("Refresh") }
            }
            if (state.chatError.isNotBlank()) {
                Text(state.chatError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (state.chatMessages.isEmpty()) {
                Text("अभी कोई message नहीं है।", style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.chatMessages, key = { it.optString("id") }) { item ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Text(item.optString("display_name", "Creator"), style = MaterialTheme.typography.labelMedium)
                            Text(item.optString("message"), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        if (state.streaming && !roomId.isNullOrBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Friendly LIVE PK Battle", style = MaterialTheme.typography.titleMedium)
                    Text("केवल अपने active Gaming LIVE के host के रूप में matchmaking शुरू करें।")
                    when (state.pkStatus) {
                        "waiting" -> Text("🌐 दूसरे वास्तविक LIVE creator का इंतज़ार हो रहा है…")
                        "matched" -> {
                            Text("⚔️ Opponent: ${state.pkOpponentName}")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("आपके LIVE likes: ${state.pkOwnScore}")
                                Text("Opponent likes: ${state.pkOpponentScore}")
                            }
                        }
                        else -> Text("कोई सक्रिय PK search या battle नहीं है।")
                    }
                    if (state.pkStatus == "idle") {
                        Button(
                            enabled = !state.pkBusy,
                            onClick = { gamingViewModel.joinPkQueue(roomId) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (state.pkBusy) "Joining queue…" else "🌐 Find real opponent") }
                    } else {
                        OutlinedButton(
                            enabled = !state.pkBusy,
                            onClick = { gamingViewModel.cancelPk() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (state.pkBusy) "Please wait…"
                                else if (state.pkStatus == "matched") "End friendly battle"
                                else "Cancel search"
                            )
                        }
                    }
                }
            }
        }

        if (state.streaming && !roomId.isNullOrBlank() &&
            (state.actorRole == "host" || state.actorRole == "moderator" || state.moderationError.isNotBlank())
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Gaming LIVE moderation", style = MaterialTheme.typography.titleMedium)
                        TextButton(
                            enabled = !state.moderationLoading && state.moderationBusyUserId.isBlank(),
                            onClick = { gamingViewModel.refreshMembers(roomId) }
                        ) { Text(if (state.moderationLoading) "Loading…" else "Refresh") }
                    }
                    if (state.moderationError.isNotBlank()) {
                        Text(state.moderationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (state.members.isEmpty() && !state.moderationLoading) {
                        Text("अभी कोई requested या admitted participant नहीं है।", style = MaterialTheme.typography.bodySmall)
                    }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.members, key = { it.optString("user_id") }) { member ->
                            val memberId = member.optString("user_id")
                            val role = member.optString("role", "guest")
                            val canManage = role != "host" && (state.actorRole == "host" || role != "moderator")
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(
                                    "${member.optString("display_name", "Guest")} · $role · ${member.optString("status")}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    "Camera permission: ${if (member.optBoolean("camera_allowed")) "allowed" else "blocked"} · Camera active: ${if (member.optBoolean("camera_enabled")) "yes" else "no"} · Mic permission: ${if (member.optBoolean("microphone_allowed")) "allowed" else "blocked"} · Mic active: ${if (member.optBoolean("microphone_enabled")) "yes" else "no"}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (canManage) {
                                    val busy = state.moderationBusyUserId.isNotBlank()
                                    if (state.actorRole == "host" && member.optString("status") == "requested") {
                                        Button(
                                            enabled = !busy,
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = { gamingViewModel.admitGuestSeat(roomId, member) }
                                        ) {
                                            Text(if (state.moderationBusyUserId == memberId) "Assigning seat…" else "Admit guest to LIVE seat")
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            enabled = !busy,
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                            onClick = { gamingViewModel.setMemberCamera(roomId, member) }
                                        ) { Text(if (member.optBoolean("camera_allowed")) "Block camera" else "Allow camera") }
                                        OutlinedButton(
                                            enabled = !busy,
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                            onClick = { gamingViewModel.setMemberMicrophone(roomId, member) }
                                        ) { Text(if (member.optBoolean("microphone_allowed")) "Block mic" else "Allow mic") }
                                    }
                                    if (state.actorRole == "host" && member.optString("status") == "admitted") {
                                        OutlinedButton(
                                            enabled = !busy,
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = { gamingViewModel.toggleMemberModerator(roomId, member) }
                                        ) { Text(if (role == "moderator") "Remove moderator" else "Make moderator") }
                                    }
                                    OutlinedButton(
                                        enabled = !busy,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { gamingViewModel.removeMember(roomId, member) }
                                    ) { Text(if (state.moderationBusyUserId == memberId) "Updating…" else "Remove participant") }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { gamingViewModel.stopLive(onStop) },
            enabled = !state.pkBusy && (state.preparing || state.streaming || !roomId.isNullOrBlank()),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (state.pkBusy) "Stopping LIVE…" else "Stop Gaming LIVE") }
        Text(state.statusMessage)
        Text(
            "Game/system audio अलग से capture और WebRTC में mix नहीं किया गया है; उपलब्धता Android version और device restrictions पर निर्भर करती है।",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun NativeWalletScreen(session: NativeSession) {
    var coinBalance by remember { mutableLongStateOf(0L) }
    var giftGross by remember { mutableLongStateOf(0L) }
    var giftNet by remember { mutableLongStateOf(0L) }
    var giftFee by remember { mutableLongStateOf(0L) }
    var ledger by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var orders by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var withdrawals by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var packages by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var packagesError by remember { mutableStateOf("") }
    var earningsError by remember { mutableStateOf("") }
    var ledgerError by remember { mutableStateOf("") }
    var ordersError by remember { mutableStateOf("") }
    var withdrawalsError by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(session.userId, refresh) {
        loading = true
        error = ""
        try {
            val userId = Uri.encode(session.userId)
            var balanceTotal = 0L
            var pageStart = 0
            var pageSize: Int
            do {
                val balancePage = NativeSupabase.getRange(
                    "/rest/v1/wallet_ledger?select=coin_delta&user_id=eq.$userId&order=created_at.asc",
                    session, pageStart, pageStart + 499
                )
                pageSize = balancePage.length()
                balanceTotal += (0 until pageSize).sumOf { balancePage.optJSONObject(it)?.optLong("coin_delta") ?: 0L }
                pageStart += pageSize
            } while (pageSize == 500)
            coinBalance = balanceTotal

            try {
                val ledgerRows = NativeSupabase.get(
                    "/rest/v1/wallet_ledger?select=entry_type,coin_delta,amount_minor,currency,created_at&user_id=eq.$userId&order=created_at.desc&limit=30",
                    session
                )
                ledger = (0 until ledgerRows.length()).mapNotNull { ledgerRows.optJSONObject(it) }
                ledgerError = ""
            } catch (failure: Exception) {
                ledger = emptyList()
                ledgerError = failure.message ?: "Coin ledger history उपलब्ध नहीं है।"
            }

            try {
                val earningsRows = NativeSupabase.get(
                    "/rest/v1/creator_gift_earnings?select=coins,gross_coins,platform_fee_coins&creator_id=eq.$userId",
                    session
                )
                val earnings = (0 until earningsRows.length()).mapNotNull { earningsRows.optJSONObject(it) }
                giftGross = earnings.sumOf { it.optLong("gross_coins", it.optLong("coins")) }
                giftNet = earnings.sumOf { it.optLong("coins") }
                giftFee = earnings.sumOf { it.optLong("platform_fee_coins") }
                earningsError = ""
            } catch (failure: Exception) {
                giftGross = 0L
                giftNet = 0L
                giftFee = 0L
                earningsError = failure.message ?: "Gift earnings अभी उपलब्ध नहीं हैं।"
            }

            try {
                val orderRows = NativeSupabase.get(
                    "/rest/v1/payment_orders?select=id,provider,amount_minor,currency,status,created_at&user_id=eq.$userId&order=created_at.desc&limit=20",
                    session
                )
                orders = (0 until orderRows.length()).mapNotNull { orderRows.optJSONObject(it) }
                ordersError = ""
            } catch (failure: Exception) {
                orders = emptyList()
                ordersError = failure.message ?: "Payment order history उपलब्ध नहीं है।"
            }

            try {
                val withdrawalRows = NativeSupabase.get(
                    "/rest/v1/withdrawal_requests?select=id,amount,currency,country_code,payout_method,status,created_at&creator_id=eq.$userId&order=created_at.desc&limit=20",
                    session
                )
                withdrawals = (0 until withdrawalRows.length()).mapNotNull { withdrawalRows.optJSONObject(it) }
                withdrawalsError = ""
            } catch (failure: Exception) {
                withdrawals = emptyList()
                withdrawalsError = failure.message ?: "Withdrawal history उपलब्ध नहीं है।"
            }

            try {
                val packageRows = NativeSupabase.get(
                    "/rest/v1/coin_packages?select=id,code,coins,bonus_coins,amount_minor,currency,country_code,channel,active&active=eq.true&order=amount_minor.asc",
                    session
                )
                packages = (0 until packageRows.length()).mapNotNull { packageRows.optJSONObject(it) }
                packagesError = ""
            } catch (packageFailure: Exception) {
                packages = emptyList()
                packagesError = packageFailure.message ?: "Coin package catalogue अभी उपलब्ध नहीं है।"
            }
        } catch (e: Exception) {
            error = e.message ?: "Wallet data लोड नहीं हुआ।"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Wallet & Earnings", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = { refresh++ }, enabled = !loading) { Text("Refresh") }
        }
        Text("सिर्फ verified server ledger से मिली जानकारी दिखाई जाती है।")
        if (loading) CircularProgressIndicator()
        Card(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Verified Coin Balance", style = MaterialTheme.typography.labelLarge)
                Text(coinBalance.toString() + " Coins", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                Text("Creator gift earnings", style = MaterialTheme.typography.titleMedium)
                if (earningsError.isNotBlank()) Text("Gift earnings unavailable: $earningsError", color = MaterialTheme.colorScheme.error)
                Text("Gross: $giftGross Coins")
                Text("Your recorded net: $giftNet Coins")
                Text("Platform fee: $giftFee Coins")
            }
        }
        Text("Published Coin Packages", style = MaterialTheme.typography.titleLarge)
        Text(
            "नीचे केवल server-published package जानकारी है। Native app से coin खरीद, payment या payout शुरू नहीं किया जा सकता।",
            style = MaterialTheme.typography.bodySmall
        )
        if (packagesError.isNotBlank()) {
            Text(packagesError, color = MaterialTheme.colorScheme.error)
        }
        if (packages.isEmpty() && !loading && packagesError.isBlank()) {
            Text("अभी कोई active coin package प्रकाशित नहीं है।")
        }
        packages.forEach { packageRow ->
            val baseCoins = packageRow.optLong("coins")
            val bonusCoins = packageRow.optLong("bonus_coins")
            val totalCoins = baseCoins + bonusCoins
            val amountMinor = packageRow.optLong("amount_minor")
            val currencyCode = packageRow.optString("currency").ifBlank { "USD" }.uppercase()
            val fractionDigits = runCatching {
                java.util.Currency.getInstance(currencyCode).defaultFractionDigits
            }.getOrDefault(2).coerceAtLeast(0)
            val formattedAmount = java.math.BigDecimal.valueOf(amountMinor, fractionDigits)
                .setScale(fractionDigits, java.math.RoundingMode.HALF_UP).toPlainString()
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("$baseCoins Coins", style = MaterialTheme.typography.titleMedium)
                    Text("+$bonusCoins bonus · $totalCoins total")
                    Text("$currencyCode $formattedAmount · ${packageRow.optString("country_code").ifBlank { "Global" }}")
                    Text("Channel: ${packageRow.optString("channel").ifBlank { "Not specified" }}")
                    OutlinedButton(onClick = {}, enabled = false) { Text("Purchase unavailable") }
                }
            }
        }
        Text("Coin Ledger", style = MaterialTheme.typography.titleLarge)
        if (ledgerError.isNotBlank()) Text(ledgerError, color = MaterialTheme.colorScheme.error)
        LazyColumn(
            Modifier.weight(1f, fill = true),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ledger) { entry ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(entry.optString("entry_type").ifBlank { "Ledger entry" },
                            style = MaterialTheme.typography.titleMedium)
                        Text((if (entry.optLong("coin_delta") > 0) "+" else "") +
                            entry.optLong("coin_delta") + " Coins")
                        Text(entry.optString("created_at"), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (ledger.isEmpty() && !loading) item {
                Text("अभी कोई verified Coin Ledger entry नहीं है।")
            }
            item { Text("Payment Orders", style = MaterialTheme.typography.titleLarge) }
            if (ordersError.isNotBlank()) item { Text(ordersError, color = MaterialTheme.colorScheme.error) }
            items(orders) { order ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(order.optString("provider").ifBlank { "Payment order" })
                        Text(order.optString("currency") + " " + order.optString("amount_minor"))
                        Text("Status: " + order.optString("status"))
                        Text(order.optString("created_at"), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (orders.isEmpty() && !loading) item { Text("अभी कोई Payment Order नहीं है।") }
            item { Text("Withdrawal History", style = MaterialTheme.typography.titleLarge) }
            if (withdrawalsError.isNotBlank()) item { Text(withdrawalsError, color = MaterialTheme.colorScheme.error) }
            items(withdrawals) { request ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(request.optString("payout_method").ifBlank { "Payout request" })
                        Text(request.optString("currency") + " " + request.optString("amount"))
                        Text("Status: " + request.optString("status"))
                        Text(request.optString("created_at"), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            if (withdrawals.isEmpty() && !loading) item { Text("अभी कोई Withdrawal Request नहीं है।") }
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Text(
            "Coin खरीद और cash payout अभी बंद हैं। किसी payment या payout को इस स्क्रीन से शुरू नहीं किया जा सकता।",
            style = MaterialTheme.typography.bodySmall
        )
    }
}



private data class NativeAiMessage(val role: String, val content: String)
@Composable
fun NativeCreatorAiScreen(session: NativeSession, initialPrompt: String = "") {
    val context = LocalContext.current
    fun currentAppLanguage(): String =
        context.getSharedPreferences("newstar_preferences", Context.MODE_PRIVATE)
            .getString("language", "hi")?.takeIf { it.isNotBlank() } ?: "hi"

    var prompt by remember { mutableStateOf(initialPrompt) }
    var voiceStopSignal by remember { mutableIntStateOf(0) }
    var speechEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var speechReady by remember { mutableStateOf(false) }
    var speakingMessageIndex by remember { mutableIntStateOf(-1) }
    DisposableEffect(context) {
        val mainHandler = Handler(Looper.getMainLooper())
        val engine = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post { speechReady = status == TextToSpeech.SUCCESS }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    speakingMessageIndex = utteranceId?.substringAfterLast("-")?.toIntOrNull() ?: -1
                }
            }
            override fun onDone(utteranceId: String?) {
                val completedIndex = utteranceId?.substringAfterLast("-")?.toIntOrNull() ?: -1
                mainHandler.post {
                    if (speakingMessageIndex == completedIndex) speakingMessageIndex = -1
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val failedIndex = utteranceId?.substringAfterLast("-")?.toIntOrNull() ?: -1
                mainHandler.post {
                    if (speakingMessageIndex == failedIndex) speakingMessageIndex = -1
                }
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                val failedIndex = utteranceId?.substringAfterLast("-")?.toIntOrNull() ?: -1
                mainHandler.post {
                    if (speakingMessageIndex == failedIndex) speakingMessageIndex = -1
                }
            }
        })
        speechEngine = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            speechEngine = null
            speechReady = false
            speakingMessageIndex = -1
        }
    }
    var messages by remember { mutableStateOf<List<NativeAiMessage>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    fun speakAiMessage(index: Int, text: String) {
        val engine = speechEngine ?: return
        if (!speechReady) {
            error = "स्पीकर अभी तैयार नहीं है। कृपया एक क्षण बाद फिर कोशिश करें।"
            return
        }
        if (speakingMessageIndex == index) {
            engine.stop()
            speakingMessageIndex = -1
            return
        }
        engine.stop()
        speakingMessageIndex = -1
        val targetLocale = when {
            Regex("[\\u0900-\\u097F]").containsMatchIn(text) -> Locale.forLanguageTag("hi-IN")
            Regex("[\\u0980-\\u09FF]").containsMatchIn(text) -> Locale.forLanguageTag("bn-IN")
            Regex("[\\u0B80-\\u0BFF]").containsMatchIn(text) -> Locale.forLanguageTag("ta-IN")
            Regex("[\\u0C00-\\u0C7F]").containsMatchIn(text) -> Locale.forLanguageTag("te-IN")
            Regex("[\\u0C80-\\u0CFF]").containsMatchIn(text) -> Locale.forLanguageTag("kn-IN")
            Regex("[\\u0D00-\\u0D7F]").containsMatchIn(text) -> Locale.forLanguageTag("ml-IN")
            else -> Locale.forLanguageTag(if (currentAppLanguage().startsWith("en")) "en-US" else "en")
        }
        val languageResult = engine.setLanguage(targetLocale)
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = Locale.forLanguageTag(currentAppLanguage())
            val fallbackResult = engine.setLanguage(fallback)
            if (fallbackResult == TextToSpeech.LANG_MISSING_DATA ||
                fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.getDefault())
            }
        }
        engine.setSpeechRate(1.0f)
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ai-message-$index")
        if (result == TextToSpeech.ERROR) {
            speakingMessageIndex = -1
            error = "इस भाषा की आवाज़ उपलब्ध नहीं है। डिवाइस की Text-to-Speech सेटिंग जाँचें।"
        } else {
            error = ""
            speakingMessageIndex = index
        }
    }
    var providerStatus by remember { mutableStateOf("AI सेवा की स्थिति जाँची जा रही है…") }
    var providerSummary by remember { mutableStateOf("") }
    var conversationId by remember(session.userId) { mutableStateOf<String?>(null) }
    var historyLoading by remember(session.userId) { mutableStateOf(true) }
    val messageListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(session.userId) {
        // Restore the latest saved conversation when this screen is reopened.
        try {
            val conversations = NativeSupabase.get(
                "/rest/v1/new_star_ai_conversations?select=id&user_id=eq.${Uri.encode(session.userId)}&order=updated_at.desc&limit=1",
                session
            )
            val latestId = conversations.optJSONObject(0)?.optString("id")
                ?.takeIf { it.isNotBlank() && it != "null" }
            if (latestId != null) {
                conversationId = latestId
                val rows = NativeSupabase.get(
                    "/rest/v1/new_star_ai_messages?select=role,content&conversation_id=eq.${Uri.encode(latestId)}&user_id=eq.${Uri.encode(session.userId)}&order=created_at.asc&limit=80",
                    session
                )
                messages = (0 until rows.length()).mapNotNull { index ->
                    rows.optJSONObject(index)?.let { row ->
                        val role = row.optString("role")
                        val content = row.optString("content")
                        if (role in setOf("user", "assistant") && content.isNotBlank()) {
                            NativeAiMessage(role, content)
                        } else null
                    }
                }
            }
        } catch (e: Exception) {
            error = "पुरानी AI चैट लोड नहीं हो सकी: ${e.message ?: "कृपया दोबारा कोशिश करें।"}"
        } finally {
            historyLoading = false
        }
    }
    LaunchedEffect(session.userId) {
        providerStatus = "AI text सेवा की स्थिति जाँची जा रही है…"
        try {
            val status = NativeSupabase.invokeFunction(
                "ai-gateway",
                JSONObject().put("action", "status"),
                session
            )
            if (!status.optBoolean("ok")) throw IllegalStateException(status.optString("error", "AI status unavailable"))
            val providers = status.optJSONObject("providers") ?: JSONObject()
            val geminiStatus = providers.optJSONObject("gemini")
            val openaiStatus = providers.optJSONObject("openai")
            val openrouterStatus = providers.optJSONObject("openrouter")
            val gemini = geminiStatus?.optBoolean("configured") == true &&
                geminiStatus.optBoolean("enabledForChat")
            val openai = openaiStatus?.optBoolean("configured") == true &&
                openaiStatus.optBoolean("enabledForChat")
            val openrouter = openrouterStatus?.optBoolean("configured") == true &&
                openrouterStatus.optBoolean("enabledForChat")
            val available = buildList {
                if (gemini) add("Gemini")
                if (openai) add("OpenAI")
                if (openrouter) add("OpenRouter")
            }
            providerSummary = if (available.isEmpty()) {
                "Gateway जवाब दे रहा है, लेकिन Gemini, OpenAI या OpenRouter में से कोई text provider configured/enabled नहीं है।"
            } else {
                "Configured providers: ${available.joinToString(" · ")}. असली provider response Send दबाने पर जाँचा जाएगा।"
            }
            providerStatus = if (available.isNotEmpty()) {
                "AI gateway reachable · provider configuration found"
            } else {
                "AI gateway reachable · provider setup incomplete"
            }
        } catch (e: Exception) {
            providerStatus = "AI status जाँच नहीं हो सकी।"
            providerSummary = e.message ?: "कृपया बाद में फिर कोशिश करें।"
        }
    }

    LaunchedEffect(messages.lastOrNull()?.content, messages.size) {
        if (messages.isNotEmpty()) messageListState.animateScrollToItem(messages.lastIndex)
    }

    Column(Modifier.fillMaxSize().imePadding().padding(14.dp)) {
        Text("New Star AI Engine", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        if (historyLoading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = messageListState,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty() && !historyLoading) {
                item {
                    Text(
                        "यहाँ आपकी AI बातचीत दिखाई देगी। कोई सवाल लिखें या “एक कहानी लिखो” कहें।",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp)
                    )
                }
            }
            items(messages.size) { index ->
                val item = messages[index]
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (item.role == "user")
                            MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (item.role == "user") "You · Sent" else "New Star AI",
                            style = MaterialTheme.typography.labelMedium)
                        Text(item.content, color = MaterialTheme.colorScheme.onSurface)
                        if (item.role == "assistant") {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { speakAiMessage(index, item.content) },
                                    enabled = speechReady
                                ) {
                                    Text(
                                        if (speakingMessageIndex == index) "■ रोकें" else "🔊 सुनें",
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        OutlinedTextField(
            value = prompt,
            onValueChange = { if (it.length <= 6000) prompt = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("अपना सवाल या टेक्स्ट काम लिखें") },
            placeholder = { Text("AI को अपना मैसेज लिखें…") },
            minLines = 2,
            maxLines = 5,
            enabled = !busy,
            colors = newStarTextFieldColors()
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NativeInboxVoiceInputButton(enabled = !busy, stopSignal = voiceStopSignal) { spoken ->
                prompt = listOf(prompt.trim(), spoken).filter { it.isNotBlank() }.joinToString(" ").take(6000)
            }
            IconButton(
                modifier = Modifier.size(48.dp),
                enabled = !busy && prompt.isNotBlank(),
                onClick = {
                    // Close speech capture immediately when the user submits the prompt.
                    voiceStopSignal++
                    val text = prompt.trim()
                    val history = (messages + NativeAiMessage("user", text)).takeLast(10)
                    val payload = JSONArray()
                    history.forEach { payload.put(JSONObject().put("role", it.role).put("content", it.content)) }
                    messages = (messages + NativeAiMessage("user", text)).takeLast(40)
                    prompt = ""
                    busy = true
                    error = ""
                    scope.launch {
                        try {
                            val requestBody = JSONObject()
                                .put("messages", payload)
                                .put("mode", "creator")
                                .put("language", currentAppLanguage())
                            conversationId?.let { requestBody.put("conversation_id", it) }
                            val response = NativeSupabase.invokeFunction("ai-gateway", requestBody, session)
                            if (!response.optBoolean("ok")) throw IllegalStateException(response.optString("error", "AI reply उपलब्ध नहीं है।"))
                            conversationId = response.optString("conversation_id").takeIf { it.isNotBlank() && it != "null" }
                            if (!response.optBoolean("history_saved", false)) {
                                error = "जवाब मिल गया, लेकिन chat history सेव नहीं हुई। अगली बार फिर कोशिश करें।"
                            }
                            val answer = response.optString("answer").trim()
                            require(answer.isNotBlank()) { "AI ने खाली जवाब दिया।" }
                            messages = messages + NativeAiMessage("assistant", answer)
                        } catch (e: Exception) {
                            error = e.message ?: "AI request असफल हुई। संदेश चैट में सुरक्षित रखा गया है।"
                        } finally {
                            busy = false
                        }
                    }
                }
            ) {
                Text(if (busy) "…" else "➤", color = MaterialTheme.colorScheme.primary, fontSize = 27.sp)
            }
        }
    }
}
