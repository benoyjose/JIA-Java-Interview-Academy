<?php
declare(strict_types=1);
namespace Tests\Unit;
use App\Services\ProgressReceiptLedger;use PHPUnit\Framework\TestCase;
final class ProgressReceiptLedgerTest extends TestCase {
 public function testReceiptReplayIsIdempotent():void {$r=ProgressReceiptLedger::reconcile([['event_id'=>'e1','learner_id'=>'u1','sequence'=>1],['event_id'=>'e1','learner_id'=>'u1','sequence'=>1]],[]);$this->assertCount(1,$r['accepted']);$this->assertSame(['e1'],$r['duplicates']);}
 public function testRejectsMalformedEvents():void {$r=ProgressReceiptLedger::reconcile([['event_id'=>'','learner_id'=>'u1','sequence'=>1]],[]);$this->assertCount(1,$r['rejected']);}
 public function testKnownReceiptsAreNotReapplied():void {$r=ProgressReceiptLedger::reconcile([['event_id'=>'old','learner_id'=>'u1','sequence'=>1]],['old']);$this->assertSame([],$r['accepted']);}
}