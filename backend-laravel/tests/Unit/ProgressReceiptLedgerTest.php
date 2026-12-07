<?php
declare(strict_types=1);
namespace Tests\Unit;
use App\Services\ProgressReceiptLedger;
use PHPUnit\Framework\TestCase;
final class ProgressReceiptLedgerTest extends TestCase
{
 public function testReceiptReplayIsIdempotent():void{$e=['event_id'=>'e1','learner_id'=>'u1','sequence'=>1];$r=ProgressReceiptLedger::reconcile([$e,$e],[]);self::assertCount(1,$r['accepted']);self::assertSame(['e1'],$r['duplicates']);self::assertSame([],$r['conflicts']);}
 public function testRejectsMalformedEvents():void{$r=ProgressReceiptLedger::reconcile([['event_id'=>'','learner_id'=>'u1','sequence'=>1],['event_id'=>'e2','learner_id'=>'u1','sequence'=>0]],[]);self::assertCount(2,$r['rejected']);}
 public function testSameEventIdWithDifferentLearnerOrSequenceIsConflict():void{$a=['event_id'=>'e1','learner_id'=>'u1','sequence'=>1];$b=['event_id'=>'e1','learner_id'=>'u2','sequence'=>1];$c=['event_id'=>'e1','learner_id'=>'u1','sequence'=>2];$r=ProgressReceiptLedger::reconcile([$a,$b,$c],[]);self::assertCount(1,$r['accepted']);self::assertSame(['e1','e1'],$r['conflicts']);self::assertSame([],$r['duplicates']);}
 public function testKnownReceiptIsNotReapplied():void{$r=ProgressReceiptLedger::reconcile([['event_id'=>'old','learner_id'=>'u1','sequence'=>1]],['old']);self::assertSame([],$r['accepted']);self::assertSame(['old'],$r['duplicates']);}
}