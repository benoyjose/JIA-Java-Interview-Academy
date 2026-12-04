<?php
declare(strict_types=1);
namespace Tests\Unit;
use App\Services\DailyLearningPlan;use PHPUnit\Framework\TestCase;
final class DailyLearningPlanTest extends TestCase {
 public function testAllocatesAllAvailableMinutesToHighestRiskTopics():void {$p=DailyLearningPlan::compose([['name'=>'Streams','risk'=>20],['name'=>'Concurrency','risk'=>90]],30);$this->assertSame('Concurrency',$p[0]['topic']);$this->assertSame(30,array_sum(array_column($p,'minutes')));}
 public function testIgnoresBlankTopics():void {$this->assertSame([],DailyLearningPlan::compose([['name'=>' ']],30));}
 public function testRejectsTooShortPlan():void {$this->expectException(\InvalidArgumentException::class);DailyLearningPlan::compose([],5);}
}