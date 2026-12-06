<?php

namespace App\Http\Controllers\Api\V1;

use App\Services\StudyPlanBuilder;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;

final class StudyPlanController
{
    public function show(Request $request, StudyPlanBuilder $builder): JsonResponse
    {
        $user = $request->attributes->get('jia_user');
        abort_if($user === null, 401, 'Unauthenticated');
        $validated = $request->validate([
            'dailyMinutes' => ['nullable', 'integer', 'min:10', 'max:180'],
        ]);

        $context = $request->attributes->get('jia_academy_context');
        abort_if($context === null || empty($context->academyId), 400, 'Registered academy-app context is required for study plans.');
        $academyId = (string) $context->academyId;
        $availableMinutes = (int) ($validated['dailyMinutes'] ?? 30);
        $preferences = DB::table('learner_reminder_preferences')->where('user_id', $user->id)->first();
        $dailyGoalMinutes = (int) ($preferences->daily_goal_minutes ?? 30);
        $weeklyGoalDays = (int) ($preferences->weekly_goal_days ?? 5);
        $goalBudget = $dailyGoalMinutes === 0 ? $availableMinutes : max(10, $dailyGoalMinutes);
        $effectiveBudget = min($availableMinutes, $goalBudget);

        $lessons = DB::table('learner_lesson_progress as p')
            ->join('lessons as l', 'l.id', '=', 'p.lesson_id')
            ->join('categories as c', 'c.id', '=', 'l.category_id')
            ->join('technologies as t', 't.id', '=', 'c.technology_id')
            ->where('p.user_id', $user->id)
            ->where('t.academy_id', $academyId)
            ->where('l.status', 'PUBLISHED')
            ->where('p.progress_percent', '<', 100)
            ->whereNotExists(function ($query) use ($user): void {
                $query->selectRaw('1')->from('lesson_prerequisites as lp')
                    ->whereColumn('lp.lesson_id', 'l.id')
                    ->whereNotExists(function ($done) use ($user): void {
                        $done->selectRaw('1')->from('learner_lesson_progress as prerequisite_done')
                            ->where('prerequisite_done.user_id', $user->id)
                            ->whereColumn('prerequisite_done.lesson_id', 'lp.prerequisite_lesson_id')
                            ->where('prerequisite_done.status', 'COMPLETED');
                    });
            })
            ->orderByDesc('p.updated_at')->orderBy('l.slug')->limit(100)
            ->get(['l.slug as lessonSlug', 'l.title', 'p.progress_percent as progressPercent'])
            ->map(fn ($row): array => (array) $row)->all();

        $topics = DB::table('quiz_attempts as a')
            ->join('quiz_attempt_questions as aq', 'aq.attempt_id', '=', 'a.id')
            ->join('quiz_attempt_answers as aa', function ($join): void {
                $join->on('aa.attempt_id', '=', 'aq.attempt_id')->on('aa.position', '=', 'aq.position');
            })
            ->join('questions as q', 'q.id', '=', 'aq.question_id')
            ->join('categories as c', 'c.id', '=', 'q.category_id')
            ->where('a.user_id', $user->id)->where('a.academy_id', $academyId)->where('a.status', 'SUBMITTED')
            ->groupBy('c.slug', 'c.name')->orderByRaw('AVG(CASE WHEN aa.is_correct THEN 1.0 ELSE 0.0 END) ASC')
            ->limit(20)->get([
                'c.slug as topicSlug',
                'c.name as topicName',
                DB::raw('ROUND(AVG(CASE WHEN aa.is_correct THEN 100.0 ELSE 0.0 END), 1) AS "accuracyPercent"'),
            ])->map(fn ($row): array => (array) $row)->all();

        $prerequisites = DB::table('lesson_prerequisites as edge')
            ->join('lessons as dependent', 'dependent.id', '=', 'edge.lesson_id')
            ->join('categories as dependent_category', 'dependent_category.id', '=', 'dependent.category_id')
            ->join('technologies as technology', 'technology.id', '=', 'dependent_category.technology_id')
            ->join('lessons as prerequisite', 'prerequisite.id', '=', 'edge.prerequisite_lesson_id')
            ->join('categories as prerequisite_category', 'prerequisite_category.id', '=', 'prerequisite.category_id')
            ->where('technology.academy_id', $academyId)
            ->where('dependent.status', 'PUBLISHED')
            ->where('prerequisite.status', 'PUBLISHED')
            ->whereNotExists(function ($query) use ($user): void {
                $query->selectRaw('1')->from('learner_lesson_progress as dependent_done')
                    ->where('dependent_done.user_id', $user->id)
                    ->whereColumn('dependent_done.lesson_id', 'dependent.id')
                    ->where('dependent_done.status', 'COMPLETED');
            })
            ->whereNotExists(function ($query) use ($user): void {
                $query->selectRaw('1')->from('learner_lesson_progress as prerequisite_done')
                    ->where('prerequisite_done.user_id', $user->id)
                    ->whereColumn('prerequisite_done.lesson_id', 'prerequisite.id')
                    ->where('prerequisite_done.status', 'COMPLETED');
            })
            ->whereNotExists(function ($query) use ($user): void {
                $query->selectRaw('1')->from('lesson_prerequisites as prerequisite_edge')
                    ->whereColumn('prerequisite_edge.lesson_id', 'prerequisite.id')
                    ->whereNotExists(function ($done) use ($user): void {
                        $done->selectRaw('1')->from('learner_lesson_progress as parent_done')
                            ->where('parent_done.user_id', $user->id)
                            ->whereColumn('parent_done.lesson_id', 'prerequisite_edge.prerequisite_lesson_id')
                            ->where('parent_done.status', 'COMPLETED');
                    });
            })
            ->groupBy('prerequisite.slug', 'prerequisite.title', 'prerequisite_category.slug')
            ->orderBy('prerequisite.slug')->limit(25)
            ->get([
                'prerequisite.slug as lessonSlug',
                'prerequisite.title',
                'prerequisite_category.slug as topicSlug',
                DB::raw("string_agg(DISTINCT dependent.slug, ',' ORDER BY dependent.slug) as unlocks_lesson_slugs"),
            ])->map(fn ($row): array => [
                'lessonSlug' => (string) $row->lessonSlug,
                'title' => (string) $row->title,
                'topicSlug' => (string) $row->topicSlug,
                'unlocksLessonSlugs' => $row->unlocks_lesson_slugs === null ? [] : explode(',', $row->unlocks_lesson_slugs),
            ])->all();

        $reviews = DB::table('learner_revision_schedules as s')
            ->join('lessons as l', 'l.id', '=', 's.lesson_id')
            ->join('categories as c', 'c.id', '=', 'l.category_id')
            ->where('s.user_id', $user->id)->where('s.academy_id', $academyId)
            ->where('s.due_at', '<=', now())->where('l.status', 'PUBLISHED')
            ->whereNotExists(function ($query) use ($user): void {
                $query->selectRaw('1')->from('lesson_prerequisites as lp')
                    ->whereColumn('lp.lesson_id', 'l.id')
                    ->whereNotExists(function ($done) use ($user): void {
                        $done->selectRaw('1')->from('learner_lesson_progress as prerequisite_done')
                            ->where('prerequisite_done.user_id', $user->id)
                            ->whereColumn('prerequisite_done.lesson_id', 'lp.prerequisite_lesson_id')
                            ->where('prerequisite_done.status', 'COMPLETED');
                    });
            })
            ->orderBy('s.due_at')->orderBy('l.slug')->limit(50)
            ->get(['l.slug as lessonSlug', 'l.title', 'c.slug as topicSlug', 's.due_at as dueAt'])
            ->map(fn ($row): array => [
                'lessonSlug' => (string) $row->lessonSlug,
                'title' => (string) $row->title,
                'topicSlug' => (string) $row->topicSlug,
                'dueAt' => (string) $row->dueAt,
            ])->all();

        $starterLessons = DB::table('lessons as l')
            ->join('categories as c', 'c.id', '=', 'l.category_id')
            ->join('technologies as t', 't.id', '=', 'c.technology_id')
            ->where('t.academy_id', $academyId)->where('l.status', 'PUBLISHED')
            ->whereNotExists(function ($query) use ($user): void {
                $query->selectRaw('1')->from('lesson_prerequisites as lp')
                    ->whereColumn('lp.lesson_id', 'l.id')
                    ->whereNotExists(function ($done) use ($user): void {
                        $done->selectRaw('1')->from('learner_lesson_progress as prerequisite_done')
                            ->where('prerequisite_done.user_id', $user->id)
                            ->whereColumn('prerequisite_done.lesson_id', 'lp.prerequisite_lesson_id')
                            ->where('prerequisite_done.status', 'COMPLETED');
                    });
            })
            ->whereNotExists(function ($query) use ($user): void {
                $query->selectRaw('1')->from('learner_lesson_progress as completed')
                    ->where('completed.user_id', $user->id)
                    ->whereColumn('completed.lesson_id', 'l.id')
                    ->where('completed.status', 'COMPLETED');
            })
            ->orderBy('t.sort_order')->orderBy('c.sort_order')->orderBy('l.slug')->limit(5)
            ->get(['l.slug as lessonSlug', 'l.title', 'c.slug as topicSlug'])
            ->map(fn ($row): array => (array) $row)->all();

        $lessonFingerprint = DB::table('lessons as l')
            ->join('categories as c', 'c.id', '=', 'l.category_id')
            ->join('technologies as t', 't.id', '=', 'c.technology_id')
            ->leftJoin('lesson_revisions as r', 'r.id', '=', 'l.published_revision_id')
            ->where('t.academy_id', $academyId)->where('l.status', 'PUBLISHED')
            ->orderBy('l.slug')
            ->selectRaw("t.slug || ':' || t.sort_order::text || ':' || t.name || '/' || c.slug || ':' || c.sort_order::text || ':' || c.name || '/' || l.slug || ':' || COALESCE(r.revision_number, l.content_revision, 1)::text AS fingerprint_part")
            ->get()->pluck('fingerprint_part')->all();
        $edgeFingerprint = DB::table('lesson_prerequisites as lp')
            ->join('lessons as child', 'child.id', '=', 'lp.lesson_id')
            ->join('categories as cc', 'cc.id', '=', 'child.category_id')
            ->join('technologies as tc', 'tc.id', '=', 'cc.technology_id')
            ->join('lessons as parent', 'parent.id', '=', 'lp.prerequisite_lesson_id')
            ->where('tc.academy_id', $academyId)
            ->where('child.status', 'PUBLISHED')->where('parent.status', 'PUBLISHED')
            ->orderBy('child.slug')->orderBy('parent.slug')
            ->get(['child.slug as childSlug', 'parent.slug as parentSlug'])
            ->map(fn ($row): string => $row->childSlug.'>'.$row->parentSlug)->all();
        $curriculumFingerprint = md5(implode('|', $lessonFingerprint).'#'.implode('|', $edgeFingerprint));

        return response()->json([
            'academyId' => $academyId,
            'generatedAt' => now()->toISOString(),
            'dailyMinutes' => $effectiveBudget,
            'availableMinutes' => $availableMinutes,
            'dailyGoalMinutes' => $dailyGoalMinutes,
            'weeklyGoalDays' => $weeklyGoalDays,
            'planVersion' => 3,
            'masteryModelVersion' => 1,
            'curriculumFingerprint' => $curriculumFingerprint,
            'curriculumPrerequisitesEnabled' => true,
            'tasks' => $builder->build($lessons, $topics, $effectiveBudget, $prerequisites, $reviews, $starterLessons),
        ]);
    }
}
