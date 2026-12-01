package com.nihad64.rotam.ui.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import org.json.JSONObject
import org.json.JSONArray
import kotlinx.coroutines.tasks.await
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal val rotamVoices = listOf("Kore","Puck","Aoede")
internal const val voiceSampleText = "Günaydın. Bugünkü planlarına birlikte bakalım."
private val http = okhttp3.OkHttpClient.Builder().callTimeout(65, java.util.concurrent.TimeUnit.SECONDS).build()
private data class Sound(val inlineData:ByteArray,val mimeType:String)
private val audioCache = object : android.util.LruCache<Triple<String,String,String>, Sound>(3 * 1024 * 1024) {
    override fun sizeOf(key: Triple<String,String,String>, value: Sound) = value.inlineData.size
}

internal class VoiceQuotaException : Exception("Gemini ses kullanım sınırına ulaştı. Biraz sonra tekrar deneyebilirsin.")

private suspend fun synthesize(context:Context,message:String,voice:String):Sound {
    val user=com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?:error("Rotam AI sesi için giriş yap.")
    com.nihad64.rotam.security.DatasetAccess.require(context)
    require(message.length in 1..5000 && voice in rotamVoices)
    val owner=user.uid
    val app=com.google.firebase.FirebaseApp.getInstance()
    val options=app.options
    val token=com.google.firebase.appcheck.FirebaseAppCheck.getInstance().getLimitedUseAppCheckToken().await().token
    val auth=user.getIdToken(false).await().token?:error("Google oturumu doğrulanamadı.")
    check(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid==owner)
    val prebuilt=JSONObject().put("voiceName",voice)
    val config=JSONObject().put("responseModalities",JSONArray().put("AUDIO")).put("speechConfig",JSONObject()
        .put("voiceConfig",JSONObject().put("prebuiltVoiceConfig",prebuilt)))
    val contents=JSONObject().put("role","user").put("parts",JSONArray().put(JSONObject().put("text",message)))
    val payload=JSONObject().put("contents",JSONArray().put(contents)).put("generationConfig",config)
    @Suppress("DEPRECATION")
    val cert=context.packageManager.getPackageInfo(context.packageName,android.content.pm.PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
    val builder=okhttp3.Request.Builder()
        .url("https://firebasevertexai.googleapis.com/v1beta/projects/${options.projectId}/models/gemini-3.8-flash-tts:generateContent")
        .header("x-goog-api-key",options.apiKey).header("X-Firebase-AppId",options.applicationId)
        .header("X-Firebase-AppCheck",token).header("X-Android-Package",context.packageName)
    if(cert!=null)builder.header("X-Android-Cert",java.security.MessageDigest.getInstance("SHA-1").digest(cert.toByteArray()).joinToString(""){"%02X".format(it)})
    builder.header("Authorization","Firebase $auth")
    val call=http.newCall(builder.post(payload.toString().toRequestBody("application/json".toMediaType())).build())
    return suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object:okhttp3.Callback {
            override fun onFailure(call:okhttp3.Call,e:java.io.IOException){if(cont.isActive)cont.resumeWithException(e)}
            override fun onResponse(call:okhttp3.Call,response:okhttp3.Response){
                try {
                    val sound=response.use {
                        if (it.code == 429) throw VoiceQuotaException()
                        check(it.isSuccessful){"Ses hizmeti (${it.code})"}
                        val body=it.body?:error("Ses yanıtı boş.");require(body.contentLength()<=16*1024*1024);val bytes=body.byteStream().use{stream->com.nihad64.rotam.security.InputBounds.read(stream,16*1024*1024)};require(bytes.size<=16*1024*1024);val parts=JSONObject(String(bytes,Charsets.UTF_8)).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                        val audio=(0 until parts.length()).firstNotNullOf{n->parts.getJSONObject(n).optJSONObject("inlineData")}
                        Sound(android.util.Base64.decode(audio.getString("data"),android.util.Base64.DEFAULT),audio.getString("mimeType")).also{sound->require(sound.inlineData.size<=10*1024*1024)}
                    }
                    if(cont.isActive)cont.resume(sound)
                }catch(e:Exception){if(cont.isActive)cont.resumeWithException(e)}
            }
        })
    }
}

internal fun clearSpeechCache(){audioCache.evictAll()}

private suspend fun soundFor(context:Context, message:String, voice:String):Sound {
    val owner=com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid?:error("Rotam AI sesi için giriş yap.")
    com.nihad64.rotam.security.DatasetAccess.require(context)
    val key = Triple(owner,voice,message)
    audioCache.get(key)?.let { return it }
    val clip = when(message) { studyQuestion -> "study"; draftAnnouncement -> "draft"; else -> null }
    val saved = clip?.let { File(context.cacheDir,"speech-v1-$it-$voice.wav") }
    if (saved != null) withContext(Dispatchers.IO) {
        if(saved.isFile) runCatching { saved.readBytes() }.getOrNull() else null
    }?.takeIf { it.size > 44 && String(it,0,4,Charsets.US_ASCII) == "RIFF" }?.let {
        return Sound(it,"audio/wav").also { sound -> audioCache.put(key,sound) }
    }
    val sound = synthesize(context,message,voice)
    audioCache.put(key,sound)
    if(saved != null && sound.mimeType.equals("audio/wav",true)) withContext(Dispatchers.IO) {
        runCatching {
            val temp=File.createTempFile("speech-cache-", ".tmp",context.cacheDir)
            try { temp.writeBytes(sound.inlineData);temp.renameTo(saved) } finally { temp.delete() }
        }
    }
    return sound
}

internal suspend fun readWithGemini(context: Context, message: String, selectedVoice: String? = null, onPlaying: () -> Unit) {
    val voice=selectedVoice ?: context.getSharedPreferences("rotam_voice",0).getString("voice","Kore")?.takeIf{it in rotamVoices}?:"Kore"
    if (message == voiceSampleText) {
        playSpeech(context, voice, null, onPlaying)
        return
    }
    coroutineScope {
        // Start a long reply at a sentence boundary while rendering the remainder in the same voice.
        val boundary = if (message.length >= 220) Regex("""[.!?]\s+""").findAll(message)
            .firstOrNull { it.range.last in 30..190 }?.range?.last else null
        val parts = if (boundary == null) listOf(message) else listOf(message.take(boundary + 1).trimEnd(), message.drop(boundary + 1))
        val pending = parts.map { part -> async(start=CoroutineStart.LAZY) {
            soundFor(context,part,voice)
        } }
        for ((index, data) in pending.withIndex()) {
            playSpeech(context,voice,data.await()) {
                if (index == 0) onPlaying()
                pending.getOrNull(index + 1)?.start()
            }
        }
    }
}

private suspend fun playSpeech(context:Context, voice:String, sound:Sound?, onPlaying:()->Unit) {
    val player = MediaPlayer()
    try {
        player.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        if (sound == null) {
            val resource = when (voice) {
                "Puck" -> com.nihad64.rotam.R.raw.preview_puck
                "Aoede" -> com.nihad64.rotam.R.raw.preview_aoede
                else -> com.nihad64.rotam.R.raw.preview_kore
            }
            context.resources.openRawResourceFd(resource).use { player.setDataSource(it.fileDescriptor,it.startOffset,it.length) }
        } else {
            withContext(Dispatchers.IO) {
                val file = File.createTempFile("rotam-voice-", ".wav", context.cacheDir)
                try {
                    file.outputStream().use { output ->
                        val bytes = sound.inlineData
                        if (sound.mimeType.startsWith("audio/L16", true) || sound.mimeType.startsWith("audio/pcm", true)) {
                            val sampleRate = Regex("rate=(\\d+)").find(sound.mimeType)?.groupValues?.get(1)?.toIntOrNull() ?: 24000
                            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                            header.put("RIFF".toByteArray()).putInt(bytes.size + 36).put("WAVEfmt ".toByteArray())
                                .putInt(16).putShort(1).putShort(1).putInt(sampleRate).putInt(sampleRate * 2)
                                .putShort(2).putShort(16).put("data".toByteArray()).putInt(bytes.size)
                            output.write(header.array())
                        }
                        output.write(bytes)
                    }
                    FileInputStream(file).use { player.setDataSource(it.fd) }
                } finally { file.delete() }
            }
        }
        suspendCancellableCoroutine<Unit> { continuation ->
            player.setOnCompletionListener { if (continuation.isActive) continuation.resume(Unit) }
            player.setOnErrorListener { _, _, _ ->
                if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Ses oynatılamadı."))
                true
            }
            player.setOnPreparedListener {
                if (continuation.isActive) { it.start(); onPlaying() }
            }
            player.prepareAsync()
        }
    } finally {
        player.release()
    }
}

/** Shared capture configuration for Plan Ekle and the compact Home bar. */
internal fun rotamVoiceRecorder(context:Context,file:File):android.media.MediaRecorder {
 @Suppress("DEPRECATION") val source=if(android.os.Build.VERSION.SDK_INT>=31)android.media.MediaRecorder(context)else android.media.MediaRecorder()
 try{source.setAudioSource(android.media.MediaRecorder.AudioSource.MIC);source.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4);source.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC);source.setAudioSamplingRate(16000);source.setAudioEncodingBitRate(64000);source.setOutputFile(file.absolutePath);source.prepare();source.start();return source}catch(e:Exception){source.release();throw e}
}

internal suspend fun transcribeRecording(file:File, mimeType: String = "audio/mp4"):String {
    val owner=com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid?:error("Sesle planlamak için giriş yap.")
    com.nihad64.rotam.security.DatasetAccess.require(com.nihad64.rotam.RotamApp.container.app)
    require(file.length() in 1..10*1024*1024L)
    val bytes=withContext(Dispatchers.IO){file.readBytes()}
    val prompt=com.google.firebase.ai.type.content {
        text("Türkçe ses kaydını olduğu gibi yaz. Yalnızca konuşulan metni döndür. Konuşma yoksa [SESSİZ] döndür.")
        inlineData(bytes,mimeType)
    }
    val response=com.google.firebase.Firebase.ai(backend=GenerativeBackend.googleAI(),useLimitedUseAppCheckTokens=true)
        .generativeModel(GeminiService.MODEL).generateContent(prompt)
    check(com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid==owner)
    return response.text?.trim()?.takeUnless{it.isBlank()||it=="[SESSİZ]"}?:error("Ses algılanmadı")
}
