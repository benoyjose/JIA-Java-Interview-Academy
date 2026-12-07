<?php
declare(strict_types=1);
namespace App\Services;
use DateTimeZone;
use InvalidArgumentException;
/** Shared fail-closed validation for reminder preference writes. */
final class LearnerReminderPreferencePolicy
{
 public static function validate(array $values): void
 {
  $timezone=$values['timezone']??null;
  if(!is_string($timezone)||($timezone!=='UTC'&&!in_array($timezone,DateTimeZone::listIdentifiers(DateTimeZone::ALL_WITH_BC),true))) throw new InvalidArgumentException('A valid IANA timezone is required.');
  self::wallClock($values['reminderTime']??null,'Reminder time');
  $start=$values['quietStart']??null; $end=$values['quietEnd']??null;
  if(($start===null)!==($end===null)) throw new InvalidArgumentException('Quiet start and end must both be set or both be omitted.');
  if($start!==null){self::wallClock($start,'Quiet start');self::wallClock($end,'Quiet end');if($start===$end)throw new InvalidArgumentException('Quiet start and end must differ.');}
  $daily=filter_var($values['dailyGoalMinutes']??null,FILTER_VALIDATE_INT);
  $weekly=filter_var($values['weeklyGoalDays']??null,FILTER_VALIDATE_INT);
  if($daily===false||$daily<5||$daily>240)throw new InvalidArgumentException('Daily goal must be between 5 and 240 minutes.');
  if($weekly===false||$weekly<1||$weekly>7)throw new InvalidArgumentException('Weekly goal must be between 1 and 7 days.');
 }
 private static function wallClock(mixed $value,string $label):void
 { if(!is_string($value)||!preg_match('/^(?:[01]\d|2[0-3]):[0-5]\d$/',$value))throw new InvalidArgumentException($label.' must use HH:mm (24-hour) format.'); }
}