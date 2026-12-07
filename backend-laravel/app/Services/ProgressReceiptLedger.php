<?php
declare(strict_types=1);
namespace App\Services;
final class ProgressReceiptLedger
{
 public static function reconcile(array $events,array $knownReceiptIds):array
 {
  $known=array_fill_keys(array_map('strval',$knownReceiptIds),true);$seen=[];$accepted=[];$duplicates=[];$conflicts=[];$rejected=[];
  foreach($events as $event){
   $id=trim((string)($event['event_id']??''));$learner=trim((string)($event['learner_id']??''));$sequence=filter_var($event['sequence']??null,FILTER_VALIDATE_INT);
   if($id===''||$learner===''||$sequence===false||$sequence<1){$rejected[]=$id?:'(missing-id)';continue;}
   $identity=['learner_id'=>$learner,'sequence'=>$sequence];
   if(isset($seen[$id])){if($seen[$id]!==$identity)$conflicts[]=$id;else $duplicates[]=$id;continue;}
   $seen[$id]=$identity;
   if(isset($known[$id])){$duplicates[]=$id;continue;}
   $known[$id]=true;$accepted[]=['event_id'=>$id,'learner_id'=>$learner,'sequence'=>$sequence];
  }
  return ['accepted'=>$accepted,'duplicates'=>$duplicates,'conflicts'=>$conflicts,'rejected'=>$rejected,'accepted_count'=>count($accepted)];
 }
}