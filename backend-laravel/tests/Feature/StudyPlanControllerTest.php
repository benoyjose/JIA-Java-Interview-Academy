<?php

declare(strict_types=1);

namespace Tests\Feature;

use App\Http\Controllers\Api\V1\StudyPlanController;
use App\Services\StudyPlanBuilder;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;
use Tests\TestCase;

final class StudyPlanControllerTest extends TestCase
{
    private const USER = '63000000-0000-0000-0000-000000000001';
    private const ACADEMY = '50000000-0000-0000-0000-000000000001';
    private const OTHER_ACADEMY = '50000000-0000-0000-0000-000000000002';

    protected function setUp(): void
    {
        parent::setUp();
        foreach (['learner_revision_schedules','lesson_prerequisites','learner_lesson_progress',
            'learner_reminder_preferences','quiz_attempt_answers','quiz_attempt_questions',
            'quiz_attempts','questions','lesson_revisions','lessons','categories','technologies'] as $table) {
            Schema::dropIfExists($table);
        }
        Schema::create('technologies', function (Blueprint $t): void {
            $t->uuid('id'); $t->uuid('academy_id'); $t->string('slug'); $t->string('name'); $t->integer('sort_order');
        });
        Schema::create('categories', function (Blueprint $t): void {
            $t->uuid('id'); $t->uuid('technology_id'); $t->string('slug'); $t->string('name'); $t->integer('sort_order');
        });
        Schema::create('lessons', function (Blueprint $t): void {
            $t->uuid('id'); $t->uuid('category_id'); $t->string('slug'); $t->string('title');
            $t->string('status'); $t->integer('content_revision'); $t->uuid('published_revision_id')->nullable();
        });
        Schema::create('lesson_revisions', function (Blueprint $t): void {
            $t->uuid('id'); $t->integer('revision_number');
        });
        Schema::create('lesson_prerequisites', function (Blueprint $t): void {
            $t->uuid('lesson_id'); $t->uuid('prerequisite_lesson_id');
        });
        Schema::create('learner_lesson_progress', function (Blueprint $t): void {
            $t->uuid('user_id'); $t->uuid('lesson_id'); $t->string('status');
            $t->integer('progress_percent'); $t->timestamp('updated_at');
        });
        Schema::create('learner_reminder_preferences', function (Blueprint $t): void {
            $t->uuid('user_id'); $t->unsignedSmallInteger('daily_goal_minutes'); $t->unsignedSmallInteger('weekly_goal_days');
        });
        Schema::create('quiz_attempts', function (Blueprint $t): void {
            $t->uuid('id'); $t->uuid('user_id'); $t->uuid('academy_id'); $t->string('status');
        });
        Schema::create('quiz_attempt_questions', function (Blueprint $t): void {
            $t->uuid('attempt_id'); $t->integer('position'); $t->uuid('question_id');
        });
        Schema::create('quiz_attempt_answers', function (Blueprint $t): void {
            $t->uuid('attempt_id'); $t->integer('position'); $t->boolean('is_correct');
        });
        Schema::create('questions', function (Blueprint $t): void {
            $t->uuid('id'); $t->uuid('category_id');
        });
        Schema::create('learner_revision_schedules', function (Blueprint $t): void {
            $t->uuid('user_id'); $t->uuid('academy_id'); $t->uuid('lesson_id'); $t->timestamp('due_at');
        });
    }

    public function test_planAppliesSavedDailyGoalAndReturnsStarterReasonCode(): void
    {
        $this->savePreferences(20, 4);
        $this->createLesson('starter-java', 'Java starter');

        $payload = $this->show(60);

        self::assertSame(20, $payload['dailyMinutes']);
        self::assertSame(60, $payload['availableMinutes']);
        self::assertSame(20, $payload['dailyGoalMinutes']);
        self::assertSame(4, $payload['weeklyGoalDays']);
        self::assertSame('NEW_LEARNER_START', $payload['tasks'][0]['reasonCode']);
        self::assertSame([], $payload['tasks'][0]['unlocksLessonSlugs']);
        self::assertMatchesRegularExpression('/^[a-f0-9]{32}$/', $payload['curriculumFingerprint']);
    }

    public function testUncappedDailyGoalStillReturnsPrerequisiteUnlockTargets(): void
    {
        $this->savePreferences(0, 2);
        $prerequisite = $this->createLesson('java-basics', 'Java Basics');
        $dependent = $this->createLesson('streams', 'Streams');
        DB::table('lesson_prerequisites')->insert([
            'lesson_id' => $dependent['id'],
            'prerequisite_lesson_id' => $prerequisite['id'],
        ]);

        $payload = $this->show(60);

        self::assertSame(60, $payload['dailyMinutes']);
        self::assertSame(0, $payload['dailyGoalMinutes']);
        self::assertSame(2, $payload['weeklyGoalDays']);
        self::assertSame('PREREQUISITE_REQUIRED', $payload['tasks'][0]['reasonCode']);
        self::assertSame('java-basics', $payload['tasks'][0]['lessonSlug']);
        self::assertSame(['streams'], $payload['tasks'][0]['unlocksLessonSlugs']);
    }

    public function test_planUsesTheRegisteredAcademyInsteadOfAHardCodedTenant(): void
    {
        $this->createLesson('other-academy-java', 'Other academy Java', self::OTHER_ACADEMY);

        $payload = $this->show(30, self::OTHER_ACADEMY);

        self::assertSame('other-academy-java', $payload['tasks'][0]['lessonSlug']);
    }

    private function show(int $availableMinutes, string $academyId = self::ACADEMY): array
    {
        $request = Request::create('/api/v1/me/study-plan', 'GET', ['dailyMinutes' => $availableMinutes]);
        $request->attributes->set('jia_user', (object) ['id' => self::USER]);
        $request->attributes->set('jia_academy_context', (object) ['academyId' => $academyId]);
        return (new StudyPlanController())->show($request, new StudyPlanBuilder())->getData(true);
    }

    private function savePreferences(int $dailyGoal, int $weeklyGoal): void
    {
        DB::table('learner_reminder_preferences')->insert([
            'user_id' => self::USER,
            'daily_goal_minutes' => $dailyGoal,
            'weekly_goal_days' => $weeklyGoal,
        ]);
    }

    /** @return array{id:string,slug:string} */
    private function createLesson(string $slug, string $title, string $academyId = self::ACADEMY): array
    {
        $technologyId = (string) \Illuminate\Support\Str::uuid();
        $categoryId = (string) \Illuminate\Support\Str::uuid();
        $lessonId = (string) \Illuminate\Support\Str::uuid();
        DB::table('technologies')->insert([
            'id' => $technologyId, 'academy_id' => $academyId,
            'slug' => 'java-tech', 'name' => 'Java', 'sort_order' => 1,
        ]);
        DB::table('categories')->insert([
            'id' => $categoryId, 'technology_id' => $technologyId,
            'slug' => 'core-java', 'name' => 'Core Java', 'sort_order' => 1,
        ]);
        DB::table('lessons')->insert([
            'id' => $lessonId, 'category_id' => $categoryId,
            'slug' => $slug, 'title' => $title, 'status' => 'PUBLISHED',
            'content_revision' => 1, 'published_revision_id' => null,
        ]);
        return ['id' => $lessonId, 'slug' => $slug];
    }
}
