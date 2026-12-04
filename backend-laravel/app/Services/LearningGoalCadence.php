<?php
declare(strict_types=1);
namespace App\Services;
final class LearningGoalCadence {
 public static function distribute(int $remainingUnits,int $remainingDays,int $maxPerDay): array {
  if($remainingUnits<0||$remainingDays<1||$maxPerDay<1)throw new \InvalidArgumentException('invalid cadence inputs');
  $required=$remainingUnits===0?0:(int)ceil($remainingUnits/$remainingDays);$feasible=$required<=$maxPerDay;$daily=min($maxPerDay,$required);
  return ['units_per_day'=>$daily,'required_per_day'=>$required,'feasible'=>$feasible,'overflow_units'=>$feasible?0:max(0,$remainingUnits-$maxPerDay*$remainingDays)];
 }
}