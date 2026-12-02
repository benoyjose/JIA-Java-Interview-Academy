<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Http\Controllers\Api\V1\LearnerCommitmentController;
use Carbon\CarbonImmutable;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;
use Tests\TestCase;

final class LearnerCommitmentControllerTest extends TestCase
{
    private const USER = '62000000-0000-0000-0000-000000000001';

    protected function setUp(): void
    {
        parent::setUp();
        Schema::dropIfExists('learner_commitment_sessions');
        Schema::dropIfExists('learner_daily_commitments');
        Schema::dropIfExists('learner_reminder_preferences');
        Schema::create('learner_reminder_preferences', function (Blueprint $table): void {
            $table->uuid('user_id')->primary();
            $table->boolean('enabled')->default(false);
            $table->string('timezone', 64)->default('UTC');
            $table->time('reminder_time')->default('19:00');
            $table->time('quiet_start')->nullable();
            $table->time('quiet_end')->nullable();
            $table->unsignedSmallInteger('daily_goal_minutes')->default(30);
            $table->unsignedSmallInteger('weekly_goal_days')->default(5);
            $table->timestamp('updated_at')->useCurrent();
        });
        Schema::create('learner_daily_commitments', function (Blueprint $table): void {
            $table->uuid('id')->primary();
            $table->uuid('user_id')->index();
            $table->date('local_date');
            $table->string('timezone', 64);
            $table->unsignedSmallInteger('goal_minutes')->default(30);
            $table->unsignedSmallInteger('completed_minutes')->default(0);
            $table->unsignedSmallInteger('sessions_completed')->default(0);
            $table->timestamps();
            $table->unique(['user_id', 'local_date']);
        });
        Schema::create('learner_commitment_sessions', function (Blueprint $table): void {
            $table->uuid('session_id')->primary();
            $table->uuid('user_id')->index();
            $table->date('local_date');
            $table->unsignedSmallInteger('minutes');
            $table->timestamp('created_at')->useCurrent();
        });
    }

    protected function tearDown(): void
    {
        CarbonImmutable::setTestNow();
        parent::tearDown();
    }

    public function test_dst_timezoneUsesLearnerLocalCalendarDate(): void
    {
        CarbonImmutable::setTestNow(CarbonImmutable::parse('2026-03-08T07:30:00Z'));
        $this->savePreferences(45, 4);

        $payload = (new LearnerCommitmentController())->show($this->request([
            'timezone' => 'America/New_York',
        ]))->getData(true);

        self::assertSame('2026-03-08', $payload['date']);
        self::assertSame('America/New_York', $payload['timezone']);
        self::assertSame(45, $payload['goalMinutes']);
        self::assertSame(4, $payload['weeklyGoalDays']);
    }

    public function testDuplicateSessionIsIdempotentAndWeeklyGoalCountsDistinctDays(): void
    {
        CarbonImmutable::setTestNow(CarbonImmutable::parse('2026-12-02T12:00:00Z'));
        $this->savePreferences(30, 3);
        $today = '2026-12-02';
        $this->seedCompletedDay('2026-12-01');
        $this->seedCompletedDay('2026-11-30');
        $sessionId = '72000000-0000-0000-0000-000000000001';

        $first = (new LearnerCommitmentController())->record($this->request([
            'timezone' => 'UTC', 'minutes' => 30, 'sessionId' => $sessionId,
        ]))->getData(true);
        $replay = (new LearnerCommitmentController())->record($this->request([
            'timezone' => 'UTC', 'minutes' => 30, 'sessionId' => $sessionId,
        ]))->getData(true);

        self::assertSame(30, $first['completedMinutes']);
        self::assertSame(30, $replay['completedMinutes']);
        self::assertSame(3, $replay['completedStudyDays']);
        self::assertTrue($replay['weeklyGoalMet']);
        self::assertSame(3, $replay['streakDays']);
        self::assertSame(1, DB::table('learner_commitment_sessions')->where('session_id', $sessionId)->count());
        self::assertSame(1, DB::table('learner_daily_commitments')->where('user_id', self::USER)
            ->where('local_date', $today)->value('sessions_completed'));
    }

    public function testUnfinishedCurrentDayPreservesYesterdayStreak(): void
    {
        CarbonImmutable::setTestNow(CarbonImmutable::parse('2026-12-02T12:00:00Z'));
        $this->savePreferences(20, 4);
        $this->seedCompletedDay('2026-12-01');
        $this->seedCompletedDay('2026-11-30');

        $payload = (new LearnerCommitmentController())->show($this->request(['timezone' => 'UTC']))->getData(true);

        self::assertSame(0, $payload['completedMinutes']);
        self::assertFalse($payload['goalMet']);
        self::assertSame(2, $payload['streakDays']);
    }

    private function request(array $payload): Request
    {
        $request = Request::create('/api/v1/me/commitment', 'POST', $payload);
        $request->attributes->set('jia_user', (object) ['id' => self::USER]);
        return $request;
    }

    private function savePreferences(int $dailyGoal, int $weeklyGoal): void
    {
        DB::table('learner_reminder_preferences')->insert([
            'user_id' => self::USER,
            'enabled' => false,
            'timezone' => 'UTC',
            'reminder_time' => '19:00',
            'daily_goal_minutes' => $dailyGoal,
            'weekly_goal_days' => $weeklyGoal,
            'updated_at' => now(),
        ]);
    }

    private function seedCompletedDay(string $date): void
    {
        DB::table('learner_daily_commitments')->insert([
            'id' => (string) \Illuminate\Support\Str::uuid(),
            'user_id' => self::USER,
            'local_date' => $date,
            'timezone' => 'UTC',
            'goal_minutes' => 30,
            'completed_minutes' => 30,
            'sessions_completed' => 1,
            'created_at' => now(),
            'updated_at' => now(),
        ]);
    }
}
