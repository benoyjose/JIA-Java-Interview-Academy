<?php
declare(strict_types=1);
namespace Tests\Unit;
use App\Services\LearningGoalProgress;use PHPUnit\Framework\TestCase;
final class LearningGoalProgressTest extends TestCase {
 public function testProgressIsBoundedAndReportsRemainingWork():void {$r=LearningGoalProgress::evaluate(100,140,4,2);$this->assertSame(100,$r['minutes_percent']);$this->assertSame(50,$r['sessions_percent']);$this->assertSame(0,$r['remaining_minutes']);$this->assertFalse($r['completed']);}
 public function testRejectsInvalidTargets():void {$this->expectException(\InvalidArgumentException::class);LearningGoalProgress::evaluate(0,0,1,0);}
 public function testCountsConsecutiveCalendarDays():void {$this->assertSame(3,LearningGoalProgress::streak(['2026-12-01','2026-12-02','2026-12-03']));}
}