<?php

namespace Tests\Feature;

use App\Http\Controllers\Api\V1\LearnerLibraryController;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;
use Tests\TestCase;

final class LearnerLibraryPaginationContractTest extends TestCase
{
    private const USER = '60000000-0000-0000-0000-000000000001';

    protected function setUp(): void
    {
        parent::setUp();
        Schema::dropIfExists('learner_lesson_progress');
        Schema::dropIfExists('lessons');
        Schema::create('lessons', function (Blueprint $table): void {
            $table->uuid('id')->primary();
            $table->string('slug', 120)->unique();
        });
        Schema::create('learner_lesson_progress', function (Blueprint $table): void {
            $table->uuid('user_id');
            $table->uuid('lesson_id');
            $table->unsignedInteger('content_revision');
            $table->string('status', 20);
            $table->decimal('progress_percent', 5, 2);
            $table->jsonb('last_position_json')->nullable();
            $table->timestampTz('updated_at');
            $table->primary(['user_id', 'lesson_id']);
        });

        $lessons = [];
        $progress = [];
        for ($index = 1; $index <= 205; $index++) {
            $lessonId = sprintf('73000000-0000-0000-0000-%012d', $index);
            $lessons[] = ['id' => $lessonId, 'slug' => 'lesson-' . $index];
            $progress[] = [
                'user_id' => self::USER,
                'lesson_id' => $lessonId,
                'content_revision' => 1,
                'status' => 'IN_PROGRESS',
                'progress_percent' => 25,
                'last_position_json' => null,
                'updated_at' => now()->subSeconds($index)->toDateTimeString(),
            ];
        }
        DB::table('lessons')->insert($lessons);
        DB::table('learner_lesson_progress')->insert($progress);
    }

    public function test_progress_list_is_bounded_and_uses_the_shared_learner_field_names(): void
    {
        $request = Request::create('/api/v1/me/lesson-progress', 'GET');
        $request->attributes->set('jia_user', (object) ['id' => self::USER]);

        $response = (new LearnerLibraryController())->progress($request);
        $rows = $response->getData(true);

        self::assertSame(200, $response->getStatusCode());
        self::assertCount(200, $rows);
        self::assertSame([
            'lessonSlug',
            'contentRevision',
            'status',
            'progressPercent',
            'lastPosition',
            'updatedAt',
        ], array_keys($rows[0]));
        self::assertSame('lesson-1', $rows[0]['lessonSlug']);
        self::assertSame('lesson-200', $rows[199]['lessonSlug']);
    }

    public function test_progress_list_requires_an_authenticated_learner(): void
    {
        $response = (new LearnerLibraryController())->progress(Request::create('/api/v1/me/lesson-progress', 'GET'));

        self::assertSame(401, $response->getStatusCode());
    }
}
