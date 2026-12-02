<?php

declare(strict_types=1);

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration {
    public function up(): void
    {
        if (Schema::hasTable('learner_commitment_sessions')) {
            return;
        }

        Schema::create('learner_commitment_sessions', function (Blueprint $table): void {
            $table->uuid('session_id')->primary();
            $table->uuid('user_id')->index();
            $table->date('local_date');
            $table->unsignedSmallInteger('minutes');
            $table->timestamp('created_at')->useCurrent();
            $table->index(['user_id', 'local_date'], 'learner_commitment_session_user_date_idx');
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('learner_commitment_sessions');
    }
};
