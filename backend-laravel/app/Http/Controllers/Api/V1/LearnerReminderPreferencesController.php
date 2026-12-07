<?php

declare(strict_types=1);

namespace App\Http\Controllers\Api\V1;

use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

final class LearnerReminderPreferencesController
{
    public function show(Request $request): JsonResponse
    {
        $user = $request->attributes->get('jia_user');
        abort_if($user === null, 401, 'Unauthenticated');

        $row = DB::table('learner_reminder_preferences')->where('user_id', $user->id)->first();

        return response()->json([
            'enabled' => (bool) ($row->enabled ?? false),
            'timezone' => (string) ($row->timezone ?? 'UTC'),
            'reminderTime' => $this->timeValue($row->reminder_time ?? null, '19:00'),
            'quietStart' => $this->timeValue($row->quiet_start ?? null, ''),
            'quietEnd' => $this->timeValue($row->quiet_end ?? null, ''),
            'dailyGoalMinutes' => (int) ($row->daily_goal_minutes ?? 30),
            'weeklyGoalDays' => (int) ($row->weekly_goal_days ?? 5),
            'updatedAt' => isset($row->updated_at) ? (string) $row->updated_at : null,
        ]);
    }

    public function update(Request $request): JsonResponse
    {
        $user = $request->attributes->get('jia_user');
        abort_if($user === null, 401, 'Unauthenticated');

        $values = $request->validate([
            'enabled' => ['required', 'boolean'],
            'timezone' => ['required', 'string', 'timezone', 'max:64'],
            'reminderTime' => ['required', 'date_format:H:i'],
            'quietStart' => ['nullable', 'date_format:H:i'],
            'quietEnd' => ['nullable', 'date_format:H:i'],
            'dailyGoalMinutes' => ['required', 'integer', 'min:0', 'max:240'],
            'weeklyGoalDays' => ['required', 'integer', 'min:1', 'max:7'],
        ]);

        $hasQuietStart = ($values['quietStart'] ?? null) !== null;
        $hasQuietEnd = ($values['quietEnd'] ?? null) !== null;
        if ($hasQuietStart !== $hasQuietEnd) {
            abort(422, 'quietStart and quietEnd must both be set or both be empty.');
        }
        if ($hasQuietStart && $values['quietStart'] === $values['quietEnd']) {
            abort(422, 'quietStart and quietEnd must differ.');
        }
        if ($hasQuietStart && $values['quietStart'] === $values['quietEnd']) {
            abort(422, 'quietStart and quietEnd must differ.');
        }

        DB::table('learner_reminder_preferences')->updateOrInsert(
            ['user_id' => $user->id],
            [
                'enabled' => (bool) $values['enabled'],
                'timezone' => $values['timezone'],
                'reminder_time' => $values['reminderTime'],
                'quiet_start' => $values['quietStart'] ?? null,
                'quiet_end' => $values['quietEnd'] ?? null,
                'daily_goal_minutes' => (int) $values['dailyGoalMinutes'],
                'weekly_goal_days' => (int) $values['weeklyGoalDays'],
                'updated_at' => now(),
            ],
        );

        return $this->show($request);
    }

    private function timeValue(mixed $value, string $default): string
    {
        if ($value === null || $value === '') {
            return $default;
        }

        return substr((string) $value, 0, 5);
    }
}
