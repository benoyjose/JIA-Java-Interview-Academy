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
                $table->index(['user_id', 'status', 'academy_id']);
            });
        }
        DB::statement("ALTER TABLE academy_memberships DROP CONSTRAINT IF EXISTS chk_academy_membership_status");
        DB::statement("ALTER TABLE academy_memberships ADD CONSTRAINT chk_academy_membership_status CHECK (status IN ('ACTIVE','SUSPENDED','REVOKED'))");
        // Mirror the Spring V21 default JIA membership behavior for Laravel-created accounts.
        DB::statement("INSERT INTO academy_memberships(user_id, academy_id, status, is_default, joined_at) SELECT users.id, academies.id, 'ACTIVE', TRUE, now() FROM users CROSS JOIN academies WHERE academies.code = 'JIA' AND academies.status = 'ACTIVE' ON CONFLICT (user_id, academy_id) DO NOTHING");
        DB::unprepared(<<<'SQL'
            CREATE OR REPLACE FUNCTION assign_default_academy_membership()
            RETURNS TRIGGER AS $$
            BEGIN
                INSERT INTO academy_memberships(user_id, academy_id, is_default)
                SELECT NEW.id, a.id, TRUE FROM academies a
                WHERE a.code = 'JIA' AND a.status = 'ACTIVE'
                ON CONFLICT (user_id, academy_id) DO NOTHING;
                RETURN NEW;
            END;
            $$ LANGUAGE plpgsql
            SQL);
        DB::statement("DROP TRIGGER IF EXISTS trg_users_default_academy_membership ON users");
        DB::statement("CREATE TRIGGER trg_users_default_academy_membership AFTER INSERT ON users FOR EACH ROW EXECUTE FUNCTION assign_default_academy_membership()");
        DB::statement("CREATE UNIQUE INDEX IF NOT EXISTS uq_academy_memberships_one_default ON academy_memberships(user_id) WHERE is_default = TRUE AND status = 'ACTIVE'");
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
        // Keep the check constraint identical even when Spring Flyway created the shared table first.
        DB::statement("ALTER TABLE learner_progress_events DROP CONSTRAINT IF EXISTS chk_progress_event_type");
        DB::statement("ALTER TABLE learner_progress_events ADD CONSTRAINT chk_progress_event_type CHECK (event_type IN ('LESSON_STARTED','LESSON_COMPLETED','QUESTION_ANSWERED','QUIZ_SUBMITTED','BOOKMARK_CHANGED','REVIEW_COMPLETED','CONFIDENCE_RECORDED'))");
        DB::statement("ALTER TABLE learner_progress_events DROP CONSTRAINT IF EXISTS chk_progress_event_schema");
        DB::statement("ALTER TABLE learner_progress_events ADD CONSTRAINT chk_progress_event_schema CHECK (schema_version BETWEEN 1 AND 10)");
        DB::statement("ALTER TABLE learner_progress_events DROP CONSTRAINT IF EXISTS chk_progress_event_payload_size");
        DB::statement("ALTER TABLE learner_progress_events ADD CONSTRAINT chk_progress_event_payload_size CHECK (pg_column_size(payload) <= 16384)");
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
        // These are shared canonical-schema resources. Spring Boot Flyway owns their
        // lifecycle; rolling back the Laravel compatibility app must never drop them.
    }
};
