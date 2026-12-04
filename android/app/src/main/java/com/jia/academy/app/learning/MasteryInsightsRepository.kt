package com.jia.academy.app.learning
import android.content.Context
import com.jia.academy.app.auth.SecureSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.time.Instant

class MasteryInsightsRepository(private val context:Context) {
 suspend fun load(baseUrl:String):List<TopicMastery> = withContext(Dispatchers.IO) {
  val token=SecureSessionStore(context).accessToken()?.takeIf{it.isNotBlank()}
   ?: throw IllegalStateException("Sign in to load mastery evidence.")
  val connection=(URL(baseUrl.trimEnd('/')+"/api/v1/me/mastery").openConnection() as HttpURLConnection).apply {
   requestMethod="GET";connectTimeout=8000;readTimeout=10000
   setRequestProperty("Accept","application/json");setRequestProperty("Authorization","Bearer "+token)
  }
  try {
   val status=connection.responseCode
   val stream=if(status in 200..299)connection.inputStream else connection.errorStream
   val text=stream.bufferedReader().use{it.readText()}
   if(status !in 200..299)throw IllegalStateException("Mastery request failed (HTTP $status).")
   val items=JSONObject(text).optJSONArray("topics")
   (0 until (items?.length()?:0)).map{index->val item=items!!.getJSONObject(index)
    TopicMastery(
     item.optString("topicSlug"),item.optString("topicName"),item.optInt("answers"),item.optInt("correct"),item.optInt("completedLessons"),
     item.optInt("masteryScore"),item.optString("masteryBand","NOT_ASSESSED"),
     item.optInt("confidencePercent",50),item.optBoolean("confidenceRecorded"),item.optBoolean("reviewDue"))}
  } finally {connection.disconnect()}
 }
 suspend fun recordConfidence(baseUrl:String,topicSlug:String,confidencePercent:Int) = withContext(Dispatchers.IO) {
  require(topicSlug.isNotBlank() && topicSlug.length<=160) { "Choose a valid topic." }
  require(confidencePercent in 0..100) { "Confidence must be between 0 and 100." }
  val token=SecureSessionStore(context).accessToken()?.takeIf{it.isNotBlank()}
   ?: throw IllegalStateException("Sign in to record confidence.")
  val event=JSONObject()
   .put("eventId",UUID.randomUUID().toString())
   .put("eventType","CONFIDENCE_RECORDED")
   .put("occurredAt",Instant.now().toString())
   .put("payload",JSONObject().put("topicSlug",topicSlug).put("confidencePercent",confidencePercent))
  val body=JSONObject().put("events",org.json.JSONArray().put(event))
  val connection=(URL(baseUrl.trimEnd('/')+"/api/v1/me/progress-events/batch").openConnection() as HttpURLConnection).apply {
   requestMethod="POST";connectTimeout=8000;readTimeout=10000;doOutput=true
   setRequestProperty("Accept","application/json");setRequestProperty("Content-Type","application/json")
   setRequestProperty("Authorization","Bearer "+token)
  }
  try {
   connection.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
   val status=connection.responseCode
   val stream=if(status in 200..299)connection.inputStream else connection.errorStream
   stream.bufferedReader().use{it.readText()}
   if(status !in 200..299)throw IllegalStateException("Confidence event rejected (HTTP $status).")
  } finally {connection.disconnect()}
 }
}
