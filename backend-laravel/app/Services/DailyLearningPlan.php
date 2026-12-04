<?php
declare(strict_types=1);
namespace App\Services;
final class DailyLearningPlan {
 public static function compose(array $topics,int $availableMinutes): array {
  if($availableMinutes<10||$availableMinutes>240) throw new \InvalidArgumentException('availableMinutes must be between 10 and 240');
  $clean=[];foreach($topics as $topic){$name=trim((string)($topic['name']??''));if($name==='')continue;$risk=max(0,min(100,(int)($topic['risk']??0)));$clean[]=['name'=>$name,'risk'=>$risk];}
  usort($clean,fn($a,$b)=>$b['risk']<=>$a['risk']?:strcmp($a['name'],$b['name']));
  if($clean===[])return [];
  $slots=min(count($clean),max(1,(int)floor($availableMinutes/10)));$selected=array_slice($clean,0,$slots);$base=intdiv($availableMinutes,$slots);$remainder=$availableMinutes%$slots;
  return array_map(fn($item,$i)=>['topic'=>$item['name'],'minutes'=>$base+($i<$remainder?1:0),'priority'=>$item['risk'],'activity'=>$item['risk']>=60?'REPAIR':'PRACTICE'],$selected,array_keys($selected));
 }
}