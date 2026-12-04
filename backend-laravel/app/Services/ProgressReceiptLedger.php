<?php
declare(strict_types=1);
namespace App\Services;
final class ProgressReceiptLedger {
 public static function reconcile(array $events,array $knownReceiptIds): array {
  $known=array_fill_keys(array_map('strval',$knownReceiptIds),true);$accepted=[];$duplicates=[];$rejected=[];
  foreach($events as $event){$id=trim((string)($event['event_id']??''));$learner=trim((string)($event['learner_id']??''));$sequence=(int)($event['sequence']??0);if($id===''||$learner===''||$sequence<1){$rejected[]=$id?:'(missing-id)';continue;}if(isset($known[$id])){$duplicates[]=$id;continue;}$known[$id]=true;$accepted[]=['event_id'=>$id,'learner_id'=>$learner,'sequence'=>$sequence];}
  return ['accepted'=>$accepted,'duplicates'=>$duplicates,'rejected'=>$rejected,'accepted_count'=>count($accepted)];
 }
}