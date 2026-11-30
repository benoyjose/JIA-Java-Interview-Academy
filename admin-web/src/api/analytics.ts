export type AcademyAnalyticsSummary = {
  academyId: string;
  academyCode: string;
  windowDays: 7 | 30 | 90 | number;
  totalLearners: number;
  activeLearners: number;
  lessonsCompleted: number;
  lessonViews: number;
  lessonCompletionEvents: number;
  reviewCompletions: number;
  quizAttempts: number;
  averageScorePercent: number | null;
  scoredAttempts: number;
  questionsAnswered: number;
  correctAnswers: number;
  masteryAssessedTopics: number;
  masteredTopics: number;
  reviewDueTopics: number;
  masteryModelVersion: number;
  topTopics: Array<{
    topicSlug: string;
    topicName: string;
    attempts: number;
    averageScorePercent: number | null;
  }>;
};
