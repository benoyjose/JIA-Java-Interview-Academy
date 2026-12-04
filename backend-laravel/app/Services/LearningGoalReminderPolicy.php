<?php
declare(strict_types=1);
namespace App\Services;
final class LearningGoalReminderPolicy {
 public static function decide(array $goal,\DateTimeImmutable $now): array {
  $id=trim((string)($goal['id']??''));$due=isset($goal['due_at'])?new \DateTimeImmutable((string)$goal['due_at']):null;$progress=max(0,min(100,(int)($goal['progress_percent']??0)));$last=isset($goal['last_reminded_at'])?new \DateTimeImmutable((string)$goal['last_reminded_at']):null;
  if($id==='')throw new \InvalidArgumentException('goal id required');
  if(($goal['status']??'active')!=='active'||$progress>=100)return ['send'=>false,'reason'=>'INACTIVE_OR_COMPLETE'];
  if($due===null)return ['send'=>false,'reason'=>'NO_DEADLINE'];
  if($due<$now)return ['send'=>false,'reason'=>'PAST_DEADLINE'];
  if($last!==null&&$last>$now->modify('-1 day'))return ['send'=>false,'reason'=>'COOLDOWN'];
  return ['send'=>true,'reason'=>$due<=$now->modify('+2 days')?'DUE_SOON':'PROGRESS_NUDGE'];
 }
}