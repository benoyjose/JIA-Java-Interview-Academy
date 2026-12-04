<?php
declare(strict_types=1);
namespace App\Services;
final class LearningPlanAnalytics {
 public static function summarize(array $planned,array $completed): array {
  $valid=array_values(array_unique(array_filter(array_map('strval',$planned),fn($x)=>trim($x)!=='')));
  $done=array_fill_keys(array_values(array_unique(array_filter(array_map('strval',$completed),fn($x)=>trim($x)!==''))),true);
  $completedCount=count(array_filter($valid,fn($id)=>isset($done[$id])));
  $total=count($valid);
  return ['planned_count'=>$total,'completed_count'=>$completedCount,'completion_percent'=>$total===0?0:(int)round($completedCount*100/$total),'pending_ids'=>array_values(array_filter($valid,fn($id)=>!isset($done[$id])))];
 }
 public static function weeklyConsistency(array $dailyMinutes,int $goalMinutes): array {
  if($goalMinutes<1)throw new \InvalidArgumentException('goalMinutes must be positive');
  $days=array_slice(array_map(fn($v)=>max(0,(int)$v),$dailyMinutes),-7);
  return ['active_days'=>count(array_filter($days,fn($v)=>$v>0)),'goal_days'=>count(array_filter($days,fn($v)=>$v>=$goalMinutes)),'total_minutes'=>array_sum($days),'daily_average'=>count($days)===0?0:(int)round(array_sum($days)/count($days))];
 }
}