<?php
declare(strict_types=1);
namespace App\Services;
final class LearningGoalPacing {
 public static function assess(int $target,int $completed,int $daysElapsed,int $totalDays): array {
  if($target<1||$completed<0||$daysElapsed<0||$totalDays<1||$daysElapsed>$totalDays)throw new \InvalidArgumentException('invalid goal pacing inputs');
  $expected=(int)round($target*$daysElapsed/$totalDays);$remaining=max(0,$target-$completed);$daysLeft=max(1,$totalDays-$daysElapsed);$required=(int)ceil($remaining/$daysLeft);
  return ['expected_by_now'=>$expected,'variance'=>$completed-$expected,'remaining'=>$remaining,'required_per_day'=>$required,'pace'=>$completed>=$expected?'ON_TRACK':($required>$target?'AT_RISK':'BEHIND')];
 }
}