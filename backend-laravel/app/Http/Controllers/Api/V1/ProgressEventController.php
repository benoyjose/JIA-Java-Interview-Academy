<?php

namespace App\\Http\\Controllers\\Api\\V1;

use App\\Services\\LearnerProgressEventLedger;
use Illuminate\\Http\\JsonResponse;
use Illuminate\\Http\\Request;

final class ProgressEventController
{
    public function __construct(private readonly LearnerProgressEventLedger $ledger) {}

    public function appendBatch(Request $request): JsonResponse
    {
        $user = $request->attributes->get('jia_user');
        $context = $request->attributes->get('jia_academy_context');
        abort_if($user === null, 401, 'Unauthenticated');
        abort_if($context === null || empty($context->academyId), 400, 'Registered academy-app context is required for progress events.');
        $validated = $request->validate([
            'events' => ['required', 'array', 'min:1', 'max:100'],
            'events.*' => ['required', 'array'],
        ]);
        return response()->json($this->ledger->appendBatch((string) $user->id, (string) $context->academyId, $validated['events']));
    }
}
