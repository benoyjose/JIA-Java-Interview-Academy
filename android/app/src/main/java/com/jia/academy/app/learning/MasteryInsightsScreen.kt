package com.jia.academy.app.learning
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

data class TopicMastery(
 val slug:String,
 val name:String,
 val answered:Int,
 val correct:Int,
 val completedLessons:Int,
 val masteryScore:Int=0,
 val masteryBand:String="NOT_ASSESSED",
 val confidencePercent:Int=50,
 val confidenceRecorded:Boolean=false,
 val reviewDue:Boolean=false
) {
 val accuracy:Int get()=if(answered<=0) 0 else (100.0*correct/answered).toInt()
 val band:String get()=when(masteryBand) {
  "REVIEW_DUE"->"Review due"
  "MASTERED"->"Mastered"
  "PRACTICING"->"Practicing"
  "DEVELOPING"->"Developing"
  else->if(answered==0)"Not assessed" else "Developing"
 }
}
@Composable fun MasteryInsightsScreen(topics:List<TopicMastery>,modifier:Modifier=Modifier){
 Column(modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Text("Skill mastery",style=MaterialTheme.typography.headlineSmall)
  Text("Scores are based on submitted objective answers; unopened lessons do not count as mastery.")
  if(topics.isEmpty()) Text("Complete a quiz to begin building your mastery profile.")
  topics.sortedBy{if(it.answered==0)-1 else it.masteryScore}.forEach{topic->
   Card(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
    Text(topic.name,style=MaterialTheme.typography.titleMedium)
    Text(topic.band+if(topic.reviewDue)" · Review recommended" else "")
    LinearProgressIndicator(progress={topic.masteryScore.coerceIn(0,100)/100f},modifier=Modifier.fillMaxWidth())
    Text(topic.masteryScore.toString()+"% mastery · "+topic.correct+" correct of "+topic.answered+" answers · "+topic.completedLessons+" lessons completed",style=MaterialTheme.typography.bodySmall)
   }}
  }
 }
}
