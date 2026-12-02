<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api\V1;

use App\Services\LearnerGoalProgression;
use Carbon\CarbonImmutable;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Str;

final class LearnerCommitmentController
{
    public function show(Request $request): JsonResponse
    {
        $user = $request->attributes->get('jia_user');
        abort_if($user === null, 401, 'Unauthenticated');
        $input = $request->validate([
            'timezone' => ['required', 'timezone'],
            'goalMinutes' => ['sometimes', 'integer', 'min:5', 'max:240'],
        ]);
        $zone = $input['timezone'];
        $today = CarbonImmutable::now($zone)->toDateString();
        $preferences = DB::table('learner_reminder_preferences')->where('user_id', $user->id)->first();
        $row = DB::table('learner_daily_commitments')->where('user_id', $user->id)
            ->where('local_date', $today)->first();
        $goal = (int) ($row->goal_minutes ?? $input['goalMinutes']
            ?? $this->effectiveGoal((int) ($preferences->daily_goal_minutes ?? 30)));
        $completed = (int) ($row->completed_minutes ?? 0);
        $weeklyGoalDays = (int) ($preferences->weekly_goal_days ?? 5);

        $dates = DB::table('learner_daily_commitments')->where('user_id', $user->id)
            ->where('completed_minutes', '>=', DB::raw('goal_minutes'))
            ->orderByDesc('local_date')->limit(400)->pluck('local_date')->map(fn ($date): string => (string) $date)->all();
        $streak = $this->streak($dates, $today, $zone);

        $weekStart = CarbonImmutable::now($zone)->startOfWeek(CarbonImmutable::MONDAY)->toDateString();
        $completedStudyDays = DB::table('learner_daily_commitments')->where('user_id', $user->id)
            ->where('local_date', '>=', $weekStart)->where('local_date', '<=', $today)
            ->where('completed_minutes', '>=', DB::raw('goal_minutes'))->count();

        $history = DB::table('learner_daily_commitments')->where('user_id', $user->id)
            ->where('local_date', '>=', CarbonImmutable::parse($today, $zone)->subDays(6)->toDateString())
            ->where('local_date', '<=', $today)->orderByDesc('local_date')->limit(7)
            ->get(['goal_minutes', 'completed_minutes'])
            ->map(fn ($item): array => [
                'goal_minutes' => (int) $item->goal_minutes,
                'completed_minutes' => (int) $item->completed_minutes,
            ])->all();
        $recommendation = (new LearnerGoalProgression())->recommend($goal, $history);

        return response()->json([
            'date' => $today,
            'timezone' => $zone,
            'goalMinutes' => $goal,
            'completedMinutes' => $completed,
            'goalMet' => $completed >= $goal,
            'streakDays' => $streak,
            'weeklyGoalDays' => $weeklyGoalDays,
            'completedStudyDays' => $completedStudyDays,
            'weeklyGoalMet' => $completedStudyDays >= $weeklyGoalDays,
            'goalRecommendation' => [
                'recommendedGoalMinutes' => $recommendation['recommended_goal_minutes'],
                'qualifyingDays' => $recommendation['qualifying_days'],
                'sampleDays' => $recommendation['sample_days'],
                'reason' => $recommendation['reason'],
            ],
        ]);
    }

    public function record(Request $request): JsonResponse
    {
        $user = $request->attributes->get('jia_user');
        abort_if($user === null, 401, 'Unauthenticated');
        $values = $request->validate([
            'timezone' => ['required', 'timezone'],
            'minutes' => ['required', 'integer', 'min:1', 'max:240'],
            'sessionId' => ['required', 'uuid'],
            'goalMinutes' => ['sometimes', 'integer', 'min:5', 'max:240'],
        ]);
        $date = CarbonImmutable::now($values['timezone'])->toDateString();
        $preferences = DB::table('learner_reminder_preferences')->where('user_id', $user->id)->first();
        $goal = (int) ($values['goalMinutes'] ?? $this->effectiveGoal((int) ($preferences->daily_goal_minutes ?? 30)));

        DB::transaction(function () use ($user, $values, $date, $goal): void {
            $inserted = DB::table('learner_commitment_sessions')->insertOrIgnore([
                'session_id' => $values['sessionId'],
                'user_id' => $user->id,
                'local_date' => $date,
                'minutes' => $values['minutes'],
                'created_at' => now(),
            ]);
            if ($inserted === 0) {
                return;
            }

            $exists = DB::table('learner_daily_commitments')->where('user_id', $user->id)
                ->where('local_date', $date)->lockForUpdate()->first();
            if ($exists === null) {
                DB::table('learner_daily_commitments')->insert([
                    'id' => Str::uuid()->toString(),
                    'user_id' => $user->id,
                    'local_date' => $date,
                    'timezone' => $values['timezone'],
                    'goal_minutes' => $goal,
                    'completed_minutes' => min(240, (int) $values['minutes']),
                    'sessions_completed' => 1,
                    'created_at' => now(),
                    'updated_at' => now(),
                ]);
                return;
            }

            DB::table('learner_daily_commitments')->where('id', $exists->id)->update([
                'timezone' => $values['timezone'],
                'goal_minutes' => $goal,
                'completed_minutes' => min(1440, (int) $exists->completed_minutes + (int) $values['minutes']),
                'sessions_completed' => (int) $exists->sessions_completed + 1,
                'updated_at' => now(),
            ]);
        });

        return $this->show($request);
    }

    private function effectiveGoal(int $savedGoal): int
    {
        return $savedGoal === 0 ? 30 : max(5, min(240, $savedGoal));
    }

    /** @param array<int, string> $dates */
    private function streak(array $dates, string $today, string $timezone): int
    {
        $cursor = CarbonImmutable::parse($today, $timezone);
        $set = array_fill_keys($dates, true);
        if (!isset($set[$today])) {
            $cursor = $cursor->subDay();
        }
        $streak = 0;
        while (isset($set[$cursor->toDateString()])) {
            $streak++;
            $cursor = $cursor->subDay();
        }

        return $streak;
    }
}
