<?php
declare(strict_types=1);
namespace App\Services;
final class LearningGoalProgress {
 public static function evaluate(int $targetMinutes,int $completedMinutes,int $targetSessions,int $completedSessions): array {
  if($targetMinutes<1||$targetSessions<1||$completedMinutes<0||$completedSessions<0) throw new \InvalidArgumentException('Goal targets must be positive and progress cannot be negative');
  $minutes=min(100,(int)round($completedMinutes*100/$targetMinutes));
  $sessions=min(100,(int)round($completedSessions*100/$targetSessions));
  return ['minutes_percent'=>$minutes,'sessions_percent'=>$sessions,'overall_percent'=>(int)round(($minutes+$sessions)/2),'completed'=>$minutes>=100&&$sessions>=100,'remaining_minutes'=>max(0,$targetMinutes-$completedMinutes),'remaining_sessions'=>max(0,$targetSessions-$completedSessions)];
 }
 public static function streak(array $completedDates): int {
  $dates=array_values(array_unique($completedDates)); sort($dates); $streak=0; $previous=null;
  foreach($dates as $date){$day=new \DateTimeImmutable($date);if($previous===null||$previous->diff($day)->days===1)$streak++;elseif($previous->format('Y-m-d')!==$day->format('Y-m-d'))$streak=1;$previous=$day;}
  return $streak;
 }
}