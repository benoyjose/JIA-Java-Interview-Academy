package com.jia.academy.app.assessment
enum class SessionStage { REVIEW, LEARN, PRACTICE, REFLECT, COMPLETE }
data class SessionProgress(val stage:SessionStage,val completedQuestions:Int,val targetQuestions:Int,val reflectionSaved:Boolean)
object PracticeSessionFlowPolicy {
 fun next(progress:SessionProgress):SessionStage {
  require(progress.completedQuestions>=0&&progress.targetQuestions>0)
  return when(progress.stage){
   SessionStage.REVIEW->SessionStage.LEARN
   SessionStage.LEARN->SessionStage.PRACTICE
   SessionStage.PRACTICE->if(progress.completedQuestions>=progress.targetQuestions)SessionStage.REFLECT else SessionStage.PRACTICE
   SessionStage.REFLECT->if(progress.reflectionSaved)SessionStage.COMPLETE else SessionStage.REFLECT
   SessionStage.COMPLETE->SessionStage.COMPLETE
  }
 }
 fun canExit(progress:SessionProgress)=progress.stage==SessionStage.COMPLETE
}