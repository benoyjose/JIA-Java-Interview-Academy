<?php
declare(strict_types=1);
namespace App\Services;
final class LearnerMasteryProfileV2 {
 public static function aggregate(array $topicEvidence): array {
  $topics=[];foreach($topicEvidence as $topic=>$rows){$attempts=0;$correct=0;$confidence=0;$count=0;foreach($rows as $row){$a=max(0,(int)($row['attempts']??0));$c=max(0,min($a,(int)($row['correct']??0)));$attempts+=$a;$correct+=$c;$confidence+=max(0,min(100,(int)($row['confidence']??0)));$count++;}$accuracy=$attempts===0?0:(int)round($correct*100/$attempts);$avg=$count===0?0:(int)round($confidence/$count);$score=(int)round($accuracy*.7+$avg*.3);$topics[(string)$topic]=['attempts'=>$attempts,'correct'=>$correct,'accuracy_percent'=>$accuracy,'confidence_percent'=>$avg,'mastery_percent'=>$score,'at_risk'=>$score<60];}
  ksort($topics);$values=array_column($topics,'mastery_percent');return ['topics'=>$topics,'overall_percent'=>$values===[]?0:(int)round(array_sum($values)/count($values)),'at_risk_topics'=>array_keys(array_filter($topics,fn($t)=>$t['at_risk']))];
 }
}