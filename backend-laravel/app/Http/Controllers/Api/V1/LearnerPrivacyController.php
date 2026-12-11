<?php

namespace App\\Http\\Controllers\\Api\\V1;

use Illuminate\\Http\\JsonResponse;
use Illuminate\\Http\\Request;
use Illuminate\\Support\\Facades\\DB;

final class LearnerPrivacyController
{
    public function export(Request $request): JsonResponse
    {
        $user = $request->attributes->get('jia_user');
        abort_if($user === null, 401, 'Unauthenticated');
        $id = $user->id;
        $generatedAt = now()->toISOString();

        // Keep the manifest aligned with the Spring Boot portability contract.
        $includedSections = [
            'profile', 'lessonProgress', 'progressEvents', 'bookmarks', 'quizAttempts',
            'quizResponses', 'revisionSchedule', 'notificationPreferences', 'notifications',
            'dailyCommitments', 'commitmentSessions',
        ];
        $excludedSections = [
            'credentials', 'accessTokens', 'refreshTokens', 'providerSecrets',
            'otpSecrets', 'internalRiskSignals', 'adminOnlyNotes', 'answerKeys', 'hiddenTests',
        ];

        // Every collection is scoped to the token's user. Do not include secrets,
        // global authored question/answer-key material, or other users' records.
        return response()->json([
            'formatVersion' => 1,
            'generatedAt' => $generatedAt,
            'manifest' => [
                'schemaVersion' => 1,
                'generatedAtUtc' => $generatedAt,
                'includedSections' => $includedSections,
                'excludedSections' => $excludedSections,
                'omissions' => [
                    'Credentials, tokens, OTP secrets and provider secrets are never exported.',
                    'Internal risk signals and administrator-only notes are excluded.',
                    'Global question banks, answer keys, hidden tests and third-party licensed lesson bodies are not exported.',
                ],
            ],
            'profile' => DB::table('users')->where('id', $id)
                ->get(['id', 'name', 'email', 'status']),
            'lessonProgress' => DB::table('learner_lesson_progress')->where('user_id', $id)
                ->orderByDesc('updated_at')->get(['lesson_id', 'content_revision', 'status',
                    'progress_percent', 'last_position_json', 'started_at', 'completed_at', 'updated_at']),
            'progressEvents' => DB::table('learner_progress_events')->where('user_id', $id)
                ->orderByDesc('occurred_at')->orderByDesc('event_id')->get([
                    'event_id', 'academy_code', 'event_type', 'schema_version', 'occurred_at',
                    'received_at', 'lesson_id', 'payload',
                ]),
            'bookmarks' => DB::table('learner_bookmarks')->where('user_id', $id)
                ->orderByDesc('created_at')->get(['lesson_id', 'created_at']),
            'quizAttempts' => DB::table('quiz_attempts')->where('user_id', $id)
                ->orderByDesc('started_at')->get(['id', 'academy_id', 'technology_id', 'category_id',
                    'difficulty', 'mode', 'status', 'question_count', 'correct_count', 'score_percent',
                    'started_at', 'submitted_at', 'duration_seconds']),
            'quizResponses' => DB::table('quiz_attempt_answers as qa')
                ->join('quiz_attempts as a', 'a.id', '=', 'qa.attempt_id')
                ->where('a.user_id', $id)->orderByDesc('a.started_at')->orderBy('qa.position')
                ->get(['qa.attempt_id', 'qa.position', 'qa.response_json', 'qa.is_correct',
                    'qa.marks_awarded', 'qa.time_spent_ms', 'qa.answered_at']),
            'revisionSchedule' => DB::table('learner_revision_schedules')->where('user_id', $id)
                ->orderBy('due_at')->get(['academy_id', 'lesson_id', 'stage', 'due_at',
                    'last_completed_at', 'updated_at']),
            'notificationPreferences' => DB::table('learner_notification_preferences')->where('user_id', $id)
                ->get(['academy_id', 'reminders_enabled', 'push_enabled', 'quiet_start', 'quiet_end',
                    'timezone', 'updated_at']),
            'notifications' => DB::table('learner_notifications')->where('user_id', $id)
                ->orderByDesc('created_at')->get(['id', 'academy_id', 'notification_type', 'title',
                    'message', 'payload', 'status', 'scheduled_at', 'sent_at', 'created_at']),
            'dailyCommitments' => DB::table('learner_daily_commitments')->where('user_id', $id)
                ->orderByDesc('local_date')->get(['local_date', 'timezone', 'goal_minutes',
                    'completed_minutes', 'sessions_completed', 'created_at', 'updated_at']),
            'commitmentSessions' => DB::table('learner_commitment_sessions')->where('user_id', $id)
                ->orderByDesc('created_at')->orderBy('session_id')
                ->get(['session_id', 'local_date', 'minutes', 'created_at']),
        ]);
    }
}
