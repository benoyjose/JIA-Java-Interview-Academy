package com.jia.academy.app.assessment
import org.junit.Assert.*;import org.junit.Test
class PracticeSessionFlowPolicyTest {
 @Test fun practiceCannotAdvanceBeforeTarget(){assertEquals(SessionStage.PRACTICE,PracticeSessionFlowPolicy.next(SessionProgress(SessionStage.PRACTICE,2,5,false)))}
 @Test fun reflectionMustBeSaved(){assertEquals(SessionStage.REFLECT,PracticeSessionFlowPolicy.next(SessionProgress(SessionStage.REFLECT,5,5,false)));assertEquals(SessionStage.COMPLETE,PracticeSessionFlowPolicy.next(SessionProgress(SessionStage.REFLECT,5,5,true)))}
 @Test fun onlyCompletedSessionCanExit(){assertFalse(PracticeSessionFlowPolicy.canExit(SessionProgress(SessionStage.PRACTICE,5,5,false)))}
}