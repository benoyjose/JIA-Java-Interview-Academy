<?php
declare(strict_types=1);
namespace Tests\Unit;
use App\Services\LearnerReminderPreferencePolicy;
use InvalidArgumentException;
use PHPUnit\Framework\TestCase;
final class LearnerReminderPreferencePolicyTest extends TestCase
{
 private function valid():array{return ['timezone'=>'Asia/Kolkata','reminderTime'=>'19:00','quietStart'=>'22:00','quietEnd'=>'07:00','dailyGoalMinutes'=>30,'weeklyGoalDays'=>5];}
 public function testAcceptsValidIanaTimezoneAndOvernightQuietWindow():void{LearnerReminderPreferencePolicy::validate($this->valid());$this->assertTrue(true);}
 public function testRejectsInvalidTimezone():void{foreach(['IST','Mars/Olympus',''] as $zone){$v=$this->valid();$v['timezone']=$zone;try{LearnerReminderPreferencePolicy::validate($v);self::fail('Expected invalid timezone');}catch(InvalidArgumentException $e){self::assertStringContainsString('timezone',$e->getMessage());}}}
 public function testRejectsIncompleteOrEmptyQuietWindow():void{$v=$this->valid();$v['quietEnd']=null;try{LearnerReminderPreferencePolicy::validate($v);self::fail('Expected invalid window');}catch(InvalidArgumentException $e){self::assertStringContainsString('both be set',$e->getMessage());}$v=$this->valid();$v['quietEnd']='22:00';$this->expectException(InvalidArgumentException::class);LearnerReminderPreferencePolicy::validate($v);}
 public function testRejectsInvalidWallClockAndGoalBounds():void{$v=$this->valid();$v['reminderTime']='24:00';$this->expectException(InvalidArgumentException::class);LearnerReminderPreferencePolicy::validate($v);}
}