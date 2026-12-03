<?php

namespace App\Http\Middleware;

use App\Support\ApiErrorResponse;
use Closure;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Str;
use Symfony\Component\HttpFoundation\Response;

final class ResolveAcademyAppContext
{
    public function handle(Request $request, Closure $next): Response
    {
        $appCode = $request->header('X-Academy-App');
        $platform = $request->header('X-Academy-Platform');
        $applicationId = $request->header('X-Academy-Application-Id');
        $hasAnyIdentity = $appCode !== null || $platform !== null || $applicationId !== null;

        if (! $hasAnyIdentity) {
            return $this->requiresRegisteredContext($request)
                ? ApiErrorResponse::forStatus(400, 'Admin requests require registered academy-app identity headers.')
                : $next($request);
        }

        if (blank($appCode) || blank($platform) || blank($applicationId)) {
            return ApiErrorResponse::forStatus(400, 'Academy app identity headers must be supplied together.');
        }

        $identity = DB::table('academy_apps')
            ->join('academies', 'academies.id', '=', 'academy_apps.academy_id')
            ->where('academy_apps.app_code', trim($appCode))
            ->where('academy_apps.platform', strtoupper(trim($platform)))
            ->where('academy_apps.application_id', trim($applicationId))
            ->select([
                'academy_apps.app_code',
                'academy_apps.academy_id',
                'academy_apps.platform',
                'academy_apps.application_id',
                'academy_apps.status as app_status',
                'academies.status as academy_status',
            ])
            ->first();

        if ($identity === null) {
            return ApiErrorResponse::forStatus(404, 'Registered academy app identity not found.');
        }
        if (in_array($identity->app_status, ['SUSPENDED', 'RETIRED'], true)
            || $identity->academy_status !== 'ACTIVE') {
            return ApiErrorResponse::forStatus(410, 'This academy application is not active.');
        }
        if ($identity->app_status !== 'ACTIVE') {
            return ApiErrorResponse::forStatus(409, 'Academy application is not activated.');
        }

        $suppliedAcademy = $request->header('X-Academy-Id');
        if ($suppliedAcademy !== null && $suppliedAcademy !== '') {
            if (! Str::isUuid($suppliedAcademy)) {
                return ApiErrorResponse::forStatus(400, 'X-Academy-Id must be a UUID.');
            }
            if (strcasecmp($identity->academy_id, $suppliedAcademy) !== 0) {
                return ApiErrorResponse::forStatus(403, 'Requested academy does not match registered app context.');
            }
        }

        $request->attributes->set('jia_academy_context', (object) [
            'appCode' => $identity->app_code,
            'academyId' => $identity->academy_id,
            'platform' => $identity->platform,
            'applicationId' => $identity->application_id,
        ]);

        return $next($request);
    }

    private function requiresRegisteredContext(Request $request): bool
    {
        return $request->is('api/v1/admin') || $request->is('api/v1/admin/*');
    }
}
