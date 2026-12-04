<?php
declare(strict_types=1);
namespace Tests\Unit;
use App\Services\LearningPlanAnalytics;use PHPUnit\Framework\TestCase;
final class LearningPlanAnalyticsTest extends TestCase {
 public function testPlanCompletionUsesUniquePlannedIds():void {$r=LearningPlanAnalytics::summarize(['a','b','a'],['a','a']);$this->assertSame(2,$r['planned_count']);$this->assertSame(50,$r['completion_percent']);$this->assertSame(['b'],$r['pending_ids']);}
 public function testWeeklyConsistencyIgnoresNegativeMinutes():void {$r=LearningPlanAnalytics::weeklyConsistency([10,-5,20],15);$this->assertSame(2,$r['active_days']);$this->assertSame(1,$r['goal_days']);$this->assertSame(30,$r['total_minutes']);}
 public function testRejectsZeroGoal():void {$this->expectException(\InvalidArgumentException::class);LearningPlanAnalytics::weeklyConsistency([],0);}
}