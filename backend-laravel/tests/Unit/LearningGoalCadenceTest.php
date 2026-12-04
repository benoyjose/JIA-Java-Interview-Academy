<?php
declare(strict_types=1);
namespace Tests\Unit;
use App\Services\LearningGoalCadence;use PHPUnit\Framework\TestCase;
final class LearningGoalCadenceTest extends TestCase {
 public function testDistributesRemainingUnitsAcrossDays():void {$r=LearningGoalCadence::distribute(11,4,4);$this->assertSame(3,$r['units_per_day']);$this->assertTrue($r['feasible']);}
 public function testReportsInfeasibleGoal():void {$r=LearningGoalCadence::distribute(20,2,5);$this->assertFalse($r['feasible']);$this->assertSame(10,$r['overflow_units']);}
 public function testZeroRemainingWorkIsFeasible():void {$this->assertSame(0,LearningGoalCadence::distribute(0,5,2)['units_per_day']);}
}