<?php

namespace Tests\Feature;

use App\Http\Controllers\Api\V1\ProgressEventController;
use App\Services\LearnerProgressEventLedger;
use Illuminate\Http\Request;
use Symfony\Component\HttpKernel\Exception\HttpException;
use Tests\TestCase;

final class ProgressEventControllerContextTest extends TestCase
{
    public function test_batch_ingestion_requires_authenticated_learner(): void
    {
        $request = Request::create('/api/v1/me/progress-events/batch', 'POST', [
            'events' => [['eventId' => '60000000-0000-0000-0000-000000000001']],
        ]);

        try {
            (new ProgressEventController(new LearnerProgressEventLedger()))->appendBatch($request);
            self::fail('Unauthenticated progress ingestion must be rejected.');
        } catch (HttpException $exception) {
            self::assertSame(401, $exception->getStatusCode());
        }
    }

    public function test_batch_ingestion_requires_registered_academy_context(): void
    {
        $request = Request::create('/api/v1/me/progress-events/batch', 'POST', [
            'events' => [['eventId' => '60000000-0000-0000-0000-000000000001']],
        ]);
        $request->attributes->set('jia_user', (object) ['id' => '60000000-0000-0000-0000-000000000002']);

        try {
            (new ProgressEventController(new LearnerProgressEventLedger()))->appendBatch($request);
            self::fail('Progress ingestion without registered academy context must be rejected.');
        } catch (HttpException $exception) {
            self::assertSame(400, $exception->getStatusCode());
            self::assertStringContainsString('Registered academy-app context', $exception->getMessage());
        }
    }
}
