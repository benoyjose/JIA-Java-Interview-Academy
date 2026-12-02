<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration {
    public function up(): void
    {
        // Spring Boot owns production schema migrations. This guarded migration
        // lets a standalone Laravel compatibility database expose the same table.
        if (Schema::hasTable('learner_reminder_preferences')) {
            return;
        }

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

    public function down(): void
    {
        Schema::dropIfExists('learner_reminder_preferences');
    }
};
