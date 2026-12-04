<?php

namespace Tests\Feature;

use App\Http\Middleware\ResolveAcademyAppContext;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Http\Request;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;
use Symfony\Component\HttpFoundation\Response;
use Tests\TestCase;

final class ResolveAcademyAppContextTest extends TestCase
{
    private const ACADEMY = '50000000-0000-0000-0000-000000000001';

    protected function setUp(): void
    {
        parent::setUp();
        Schema::dropIfExists('academy_apps');
        Schema::dropIfExists('academies');
        Schema::create('academies', function (Blueprint $table): void {
            $table->uuid('id')->primary();
            $table->string('status', 20);
        });
        Schema::create('academy_apps', function (Blueprint $table): void {
            $table->uuid('id')->primary();
            $table->uuid('academy_id');
            $table->string('app_code', 40);
            $table->string('platform', 12);
            $table->string('application_id', 255);
            $table->string('status', 20);
        });
        DB::table('academies')->insert(['id' => self::ACADEMY, 'status' => 'ACTIVE']);
        $this->insertApp('ACTIVE');
    }

    public function test_headerless_admin_request_requires_registered_identity(): void
    {
        $response = $this->runMiddleware(Request::create('/api/v1/admin/questions/import', 'POST'));

        self::assertSame(400, $response->getStatusCode());
        self::assertSame('BAD_REQUEST', $response->getData()->code);
    }

    public function test_partial_identity_headers_are_rejected_on_non_admin_routes_too(): void
    {
        $request = Request::create('/api/v1/me/study-plan', 'GET');
        $request->headers->set('X-Academy-App', 'JIA_ANDROID');

        $response = $this->runMiddleware($request);

        self::assertSame(400, $response->getStatusCode());
    }

    public function test_headerless_legacy_learner_request_remains_compatible(): void
    {
        $response = $this->runMiddleware(Request::create('/api/v1/me/study-plan', 'GET'));

        self::assertSame(200, $response->getStatusCode());
        self::assertNull($response->getData()->context);
    }

    public function test_valid_identity_attaches_only_server_resolved_academy_context(): void
    {
        $request = $this->registeredRequest();
        $response = $this->runMiddleware($request);

        self::assertSame(200, $response->getStatusCode());
        self::assertSame(self::ACADEMY, $response->getData()->context->academyId);
        self::assertSame('JIA_ANDROID', $response->getData()->context->appCode);
    }

    public function test_client_cannot_override_registered_academy_id(): void
    {
        $request = $this->registeredRequest();
        $request->headers->set('X-Academy-Id', '50000000-0000-0000-0000-000000000099');

        $response = $this->runMiddleware($request);

        self::assertSame(403, $response->getStatusCode());
        self::assertSame('FORBIDDEN', $response->getData()->code);
    }

    public function test_suspended_app_is_rejected(): void
    {
        DB::table('academy_apps')->where('app_code', 'JIA_ANDROID')->update(['status' => 'SUSPENDED']);

        $response = $this->runMiddleware($this->registeredRequest());

        self::assertSame(410, $response->getStatusCode());
    }

    public function test_planned_app_is_not_treated_as_active(): void
    {
        DB::table('academy_apps')->where('app_code', 'JIA_ANDROID')->update(['status' => 'PLANNED']);

        $response = $this->runMiddleware($this->registeredRequest());

        self::assertSame(409, $response->getStatusCode());
    }

    public function test_each_identity_header_is_required_when_any_identity_header_is_present(): void
    {
        $headers = [
            ['X-Academy-App' => 'JIA_ANDROID', 'X-Academy-Platform' => 'android'],
            ['X-Academy-App' => 'JIA_ANDROID', 'X-Academy-Application-Id' => 'com.jia.academy.app'],
            ['X-Academy-Platform' => 'android', 'X-Academy-Application-Id' => 'com.jia.academy.app'],
        ];

        foreach ($headers as $identityHeaders) {
            $request = Request::create('/api/v1/me/study-plan', 'GET');
            foreach ($identityHeaders as $name => $value) {
                $request->headers->set($name, $value);
            }

            self::assertSame(400, $this->runMiddleware($request)->getStatusCode());
        }
    }

    public function test_malformed_client_academy_id_is_rejected_before_context_is_attached(): void
    {
        $request = $this->registeredRequest();
        $request->headers->set('X-Academy-Id', 'not-a-uuid');

        $response = $this->runMiddleware($request);

        self::assertSame(400, $response->getStatusCode());
        self::assertSame('BAD_REQUEST', $response->getData()->code);
    }

    public function test_registered_web_application_resolves_to_server_academy_context(): void
    {
        DB::table('academy_apps')->where('app_code', 'JIA_ANDROID')->update(['platform' => 'WEB']);
        $response = $this->runMiddleware($this->registeredRequest('web'));

        self::assertSame(200, $response->getStatusCode());
        self::assertSame('WEB', $response->getData()->context->platform);
    }

    public function test_malformed_app_code_and_oversized_application_id_are_rejected(): void
    {
        $request = $this->registeredRequest();
        $request->headers->set('X-Academy-App', '../other');
        self::assertSame(400, $this->runMiddleware($request)->getStatusCode());

        $request = $this->registeredRequest();
        $request->headers->set('X-Academy-Application-Id', str_repeat('x', 256));
        self::assertSame(400, $this->runMiddleware($request)->getStatusCode());
    }

    public function test_duplicate_registered_identity_is_rejected_as_ambiguous(): void
    {
        DB::table('academy_apps')->insert([
            'id' => '60000000-0000-0000-0000-000000000002',
            'academy_id' => self::ACADEMY,
            'app_code' => 'JIA_ANDROID',
            'platform' => 'ANDROID',
            'application_id' => 'com.jia.academy.app',
            'status' => 'ACTIVE',
        ]);

        self::assertSame(409, $this->runMiddleware($this->registeredRequest())->getStatusCode());
    }

    public function test_active_app_is_rejected_when_its_academy_is_inactive(): void
    {
        DB::table('academies')->where('id', self::ACADEMY)->update(['status' => 'SUSPENDED']);

        $response = $this->runMiddleware($this->registeredRequest());

        self::assertSame(410, $response->getStatusCode());
        self::assertSame('HTTP_ERROR', $response->getData()->code);
    }

    private function insertApp(string $status): void
    {
        DB::table('academy_apps')->insert([
            'id' => '60000000-0000-0000-0000-000000000001',
            'academy_id' => self::ACADEMY,
            'app_code' => 'JIA_ANDROID',
            'platform' => 'ANDROID',
            'application_id' => 'com.jia.academy.app',
            'status' => $status,
        ]);
    }

    private function registeredRequest(string $platform = 'android'): Request
    {
        $request = Request::create('/api/v1/admin/questions/import', 'POST');
        $request->headers->set('X-Academy-App', 'JIA_ANDROID');
        $request->headers->set('X-Academy-Platform', $platform);
        $request->headers->set('X-Academy-Application-Id', 'com.jia.academy.app');
        return $request;
    }

    private function runMiddleware(Request $request): Response
    {
        return app(ResolveAcademyAppContext::class)->handle(
            $request,
            static fn (Request $nextRequest): Response => response()->json([
                'context' => $nextRequest->attributes->get('jia_academy_context'),
            ])
        );
    }
}
