<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        if (!Schema::hasTable('academy_memberships')) {
            Schema::create('academy_memberships', function (Blueprint $table): void {
                $table->foreignUuid('user_id')->constrained('users')->cascadeOnDelete();
                $table->foreignUuid('academy_id')->constrained('academies')->cascadeOnDelete();
                $table->string('status', 20)->default('ACTIVE');
                $table->boolean('is_default')->default(false);
                $table->timestampTz('joined_at')->useCurrent();
                $table->primary(['user_id', 'academy_id']);
                $table->index(['academy_id', 'status', 'user_id']);
            });
        }
        // Mirror the Spring V21 default JIA membership behavior for Laravel-created accounts.
        DB::statement("INSERT INTO academy_memberships(user_id, academy_id, status, is_default, joined_at) SELECT users.id, academies.id, 'ACTIVE', TRUE, now() FROM users CROSS JOIN academies WHERE academies.code = 'JIA' AND academies.status = 'ACTIVE' ON CONFLICT (user_id, academy_id) DO NOTHING");
        if (!Schema::hasTable('learner_progress_events')) {
            Schema::create('learner_progress_events', function (Blueprint $table): void {
                $table->bigIncrements('id');
                $table->uuid('event_id');
                $table->foreignUuid('user_id')->constrained('users')->cascadeOnDelete();
                $table->string('academy_code', 40);
                $table->string('event_type', 32);
                $table->unsignedInteger('schema_version')->default(1);
                $table->timestampTz('occurred_at');
                $table->timestampTz('received_at')->useCurrent();
                $table->foreignUuid('lesson_id')->nullable()->constrained('lessons')->nullOnDelete();
                $table->jsonb('payload')->default('{}');
                $table->unique(['user_id', 'academy_code', 'event_id'], 'uq_progress_event_identity');
                $table->index(['user_id', 'academy_code', 'occurred_at', 'event_id'], 'idx_progress_events_learner_time');
            });
        }
        foreach (['projection_event_at' => fn (Blueprint $t) => $t->timestampTz('projection_event_at')->default('1970-01-01 00:00:00+00'),
                  'projection_event_id' => fn (Blueprint $t) => $t->uuid('projection_event_id')->default('00000000-0000-0000-0000-000000000000')] as $column => $definition) {
            if (!Schema::hasColumn('learner_lesson_progress', $column)) {
                Schema::table('learner_lesson_progress', fn (Blueprint $table) => $definition($table));
            }
        }
        if (!Schema::hasTable('learner_bookmark_projection')) {
            Schema::create('learner_bookmark_projection', function (Blueprint $table): void {
                $table->foreignUuid('user_id')->constrained('users')->cascadeOnDelete();
                $table->foreignUuid('lesson_id')->constrained('lessons')->cascadeOnDelete();
                $table->boolean('is_bookmarked');
                $table->timestampTz('projection_event_at');
                $table->uuid('projection_event_id');
                $table->timestampTz('updated_at')->useCurrent();
                $table->primary(['user_id', 'lesson_id']);
            });
        }
    }

    public function down(): void
    {
        Schema::dropIfExists('learner_bookmark_projection');
        if (Schema::hasColumn('learner_lesson_progress', 'projection_event_id')) {
            Schema::table('learner_lesson_progress', fn (Blueprint $table) => $table->dropColumn(['projection_event_at', 'projection_event_id']));
        }
        Schema::dropIfExists('learner_progress_events');
        Schema::dropIfExists('academy_memberships');
    }
};
