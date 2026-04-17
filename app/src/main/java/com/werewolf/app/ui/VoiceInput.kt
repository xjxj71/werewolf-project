package com.werewolf.app.ui

import android.content.Intent
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 语音输入组件
 * 使用 Android SpeechRecognizer 进行语音识别
 */
@Composable
fun VoiceInputButton(
    onResult: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    var isListening by remember { mutableStateOf(false) }
    var recognizedText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // 用 applicationContext 创建，避免 Activity 重建导致失效
    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(appContext)) {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        } else null
    }

    // 释放 SpeechRecognizer 资源
    DisposableEffect(speechRecognizer) {
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    // 权限请求
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (speechRecognizer != null) {
                isListening = true
                recognizedText = ""
                errorMessage = null
                startListening(speechRecognizer, onResult = { text ->
                    recognizedText = text
                    isListening = false
                    if (text.isNotBlank()) onResult(text)
                }, onError = { code ->
                    isListening = false
                    errorMessage = getSpeechErrorText(code)
                    Toast.makeText(appContext, "语音识别出错: ${getSpeechErrorText(code)}", Toast.LENGTH_SHORT).show()
                })
            } else {
                Toast.makeText(appContext, "语音识别不可用，请检查设备设置", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(appContext, "需要麦克风权限才能使用语音输入", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        // 语音按钮
        IconButton(
            onClick = {
                if (isListening) {
                    speechRecognizer?.stopListening()
                    isListening = false
                    if (recognizedText.isNotBlank()) {
                        onResult(recognizedText)
                        recognizedText = ""
                    }
                } else {
                    if (speechRecognizer != null) {
                        errorMessage = null
                        permissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    } else {
                        Toast.makeText(appContext, "当前设备不支持语音识别", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        ) {
            Text(
                if (isListening) "🔴" else "🎤",
                fontSize = 24.sp
            )
        }

        // 识别中提示
        if (isListening) {
            Text("正在听...", style = MaterialTheme.typography.bodySmall)
        }

        // 错误提示
        errorMessage?.let { msg ->
            Text(
                msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 1
            )
        }
    }
}

/**
 * 语音识别错误码转文字
 */
private fun getSpeechErrorText(errorCode: Int): String = when (errorCode) {
    SpeechRecognizer.ERROR_AUDIO -> "录音出错"
    SpeechRecognizer.ERROR_CLIENT -> "客户端错误"
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "权限不足"
    SpeechRecognizer.ERROR_NETWORK -> "网络错误"
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "网络超时"
    SpeechRecognizer.ERROR_NO_MATCH -> "未识别到语音"
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "识别器忙"
    SpeechRecognizer.ERROR_SERVER -> "服务端错误"
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "未检测到语音"
    else -> "未知错误($errorCode)"
}

/**
 * 简易语音识别启动器（使用 Google 语音识别 Intent）
 */
@Composable
fun VoiceInputDialog(
    onResult: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val matches = result.data?.getStringArrayListExtra(
            RecognizerIntent.EXTRA_RESULTS
        )
        val text = matches?.firstOrNull() ?: ""
        if (text.isNotBlank()) {
            onResult(text)
        }
        onDismiss()
    }

    LaunchedEffect(Unit) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "请说话...")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        speechLauncher.launch(intent)
    }
}

private fun startListening(
    speechRecognizer: SpeechRecognizer?,
    onResult: (String) -> Unit,
    onError: (Int) -> Unit
) {
    if (speechRecognizer == null) return

    val listener = object : RecognitionListener {
        override fun onResults(results: android.os.Bundle?) {
            val matches = results?.getStringArrayList(
                SpeechRecognizer.RESULTS_RECOGNITION
            )
            val text = matches?.firstOrNull() ?: ""
            onResult(text)
        }
        override fun onError(error: Int) { onError(error) }
        override fun onReadyForSpeech(params: android.os.Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: android.os.Bundle?) {}
        override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
    }

    speechRecognizer.setRecognitionListener(listener)

    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
    }
    speechRecognizer.startListening(intent)
}
