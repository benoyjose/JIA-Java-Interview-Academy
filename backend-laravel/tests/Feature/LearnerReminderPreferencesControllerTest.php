<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Http\Controllers\Api\V1\LearnerReminderPreferencesController;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;
use Illuminate\Validation\ValidationException;
use Tests\TestCase;

final class LearnerReminderPreferencesControllerTest extends TestCase
{
    private const USER = '61000000-0000-0000-0000-000000000001';
    private const OTHER = '61000000-0000-0000-0000-000000000002';

    protected function setUp(): void
    {
        parent::setUp();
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
    }

    public function test_defaults_are_returned_without_creating_a_preferences_row(): void
    {
        $request = $this->requestFor(self::USER);
        $payload = (new LearnerReminderPreferencesController())->show($request)->getData(true);
        self::assertFalse($payload['enabled']);
        self::assertSame('UTC', $payload['timezone']);
        self::assertSame('19:00', $payload['reminderTime']);
        self::assertSame('', $payload['quietStart']);
        self::assertSame('', $payload['quietEnd']);
        self::assertSame(30, $payload['dailyGoalMinutes']);
        self::assertSame(5, $payload['weeklyGoalDays']);
        $this->assertDatabaseMissing('learner_reminder_preferences', ['user_id' => self::USER]);
    }

    public function test_update_persists_goals_and_preserves_reminder_configuration(): void
    {
        DB::table('learner_reminder_preferences')->insert([
            'user_id' => self::USER, 'enabled' => true, 'timezone' => 'Asia/Kolkata',
            'reminder_time' => '20:30', 'quiet_start' => '22:00', 'quiet_end' => '07:00',
            'daily_goal_minutes' => 30, 'weekly_goal_days' => 5, 'updated_at' => now(),
        ]);
        $request = Request::create('/api/v1/me/reminder-preferences', 'PUT', [
            'enabled' => true, 'timezone' => 'Asia/Kolkata', 'reminderTime' => '20:30',
            'quietStart' => '22:00', 'quietEnd' => '07:00', 'dailyGoalMinutes' => 0, 'weeklyGoalDays' => 6,
        ]);
        $request->attributes->set('jia_user', (object) ['id' => self::USER]);
        $payload = (new LearnerReminderPreferencesController())->update($request)->getData(true);
        self::assertTrue($payload['enabled']);
        self::assertSame('Asia/Kolkata', $payload['timezone']);
        self::assertSame('20:30', $payload['reminderTime']);
        self::assertSame('22:00', $payload['quietStart']);
        self::assertSame('07:00', $payload['quietEnd']);
        self::assertSame(0, $payload['dailyGoalMinutes']);
        self::assertSame(6, $payload['weeklyGoalDays']);
        self::assertSame(1, DB::table('learner_reminder_preferences')->where('user_id', self::USER)->count());
        self::assertSame(0, (int) DB::table('learner_reminder_preferences')->where('user_id', self::OTHER)->count());
    }

    public function test_quiet_window_must_be_supplied_as_a_pair(): void
    {
        $request = Request::create('/api/v1/me/reminder-preferences', 'PUT', [
            'enabled' => false, 'timezone' => 'UTC', 'reminderTime' => '19:00',
            'quietStart' => '22:00', 'quietEnd' => null, 'dailyGoalMinutes' => 30, 'weeklyGoalDays' => 5,
        ]);
        $request->attributes->set('jia_user', (object) ['id' => self::USER]);
        $this->expectException(\Symfony\Component\HttpKernel\Exception\HttpException::class);
        (new LearnerReminderPreferencesController())->update($request);
    }

    public function test_equal_quiet_window_boundaries_are_rejected_before_persistence(): void
    {
        $request = Request::create('/api/v1/me/reminder-preferences', 'PUT', [
            'enabled' => true, 'timezone' => 'UTC', 'reminderTime' => '19:00',
            'quietStart' => '22:00', 'quietEnd' => '22:00', 'dailyGoalMinutes' => 30, 'weeklyGoalDays' => 5,
        ]);
        $request->attributes->set('jia_user', (object) ['id' => self::USER]);
        try {
            (new LearnerReminderPreferencesController())->update($request);
            self::fail('Expected equal quiet-hour boundaries to be rejected.');
        } catch (\\Symfony\\Component\\HttpKernel\\Exception\\HttpException) {
            $this->assertDatabaseMissing('learner_reminder_preferences', ['user_id' => self::USER]);
        }
    }

    public function test_preferences_require_an_authenticated_learner(): void
    {
        $this->expectException(\Symfony\Component\HttpKernel\Exception\HttpException::class);
        (new LearnerReminderPreferencesController())->show(Request::create('/api/v1/me/reminder-preferences'));
    }

    public function test_goal_bounds_are_enforced_before_preferences_are_persisted(): void
    {
        $request = Request::create('/api/v1/me/reminder-preferences', 'PUT', [
            'enabled' => true, 'timezone' => 'UTC', 'reminderTime' => '19:00',
            'dailyGoalMinutes' => 241, 'weeklyGoalDays' => 5,
        ]);
        $request->attributes->set('jia_user', (object) ['id' => self::USER]);
        try {
            (new LearnerReminderPreferencesController())->update($request);
            self::fail('Expected validation to reject a daily goal above 240 minutes.');
        } catch (ValidationException) {
            $this->assertDatabaseMissing('learner_reminder_preferences', ['user_id' => self::USER]);
        }
    }

    private function requestFor(string $userId): Request
    {
        $request = Request::create('/api/v1/me/reminder-preferences');
        $request->attributes->set('jia_user', (object) ['id' => $userId]);
        return $request;
    }
}
