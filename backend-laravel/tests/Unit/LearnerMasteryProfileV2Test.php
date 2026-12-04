<?php
declare(strict_types=1);
namespace Tests\Unit;
use App\Services\LearnerMasteryProfileV2;use PHPUnit\Framework\TestCase;
final class LearnerMasteryProfileV2Test extends TestCase {
 public function testBuildsWeightedMasteryAndRiskList():void {$r=LearnerMasteryProfileV2::aggregate(['Concurrency'=>[['attempts'=>10,'correct'=>3,'confidence'=>30]],'Streams'=>[['attempts'=>10,'correct'=>9,'confidence'=>90]]]);$this->assertSame(['Concurrency'],$r['at_risk_topics']);$this->assertSame(90,$r['topics']['Streams']['mastery_percent']);}
 public function testEmptyEvidenceIsZero():void {$this->assertSame(0,LearnerMasteryProfileV2::aggregate([])['overall_percent']);}
}