<?php
declare(strict_types=1);
namespace App\Services;
final class LearningPlanConstraints {
 public static function validate(array $plan): array {
  $errors=[];$minutes=(int)($plan['daily_minutes']??0);$days=(int)($plan['days_per_week']??0);$topics=$plan['topics']??[];
  if($minutes<10||$minutes>240)$errors[]='daily_minutes_out_of_range';
  if($days<1||$days>7)$errors[]='days_per_week_out_of_range';
  if(!is_array($topics)||count($topics)<1||count($topics)>20)$errors[]='topic_count_out_of_range';
  else {$seen=[];foreach($topics as $topic){$slug=trim((string)($topic['slug']??''));if($slug===''||isset($seen[$slug]))$errors[]='topic_slug_missing_or_duplicate';$seen[$slug]=true;}}
  return ['valid'=>$errors===[],'errors'=>array_values(array_unique($errors)),'weekly_minutes'=>max(0,$minutes)*max(0,min(7,$days))];
 }
}