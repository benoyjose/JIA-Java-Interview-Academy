<?php

namespace Tests\Unit;

use App\Services\LearnerProgressEventLedger;
use PHPUnit\Framework\TestCase;

final class LearnerProgressEventLedgerContractTest extends TestCase
{
    public function test_contract_limits_and_atomicity_are_stable(): void
    {
        self::assertSame('ALL_OR_NOTHING', LearnerProgressEventLedger::ATOMICITY);
        self::assertSame(100, LearnerProgressEventLedger::MAX_EVENTS);
        self::assertSame(262144, LearnerProgressEventLedger::MAX_BATCH_BYTES);
        self::assertSame(8192, LearnerProgressEventLedger::MAX_EVENT_PAYLOAD_BYTES);
    }
}
