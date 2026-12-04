<?php

namespace Tests\\Feature;

use Illuminate\\Support\\Facades\\Route;
use Tests\\TestCase;

final class OfflineContentSpringFirstBoundaryTest extends TestCase
{
    public function test_offline_release_manifest_routes_remain_spring_first(): void
    {
        $offlineReleaseRoutes = collect(Route::getRoutes())
            ->filter(fn ($route): bool => str_contains($route->uri(), 'content/releases'))
            ->map(fn ($route): string => implode('|', $route->methods()) . ' ' . $route->uri())
            ->values()
            ->all();

        self::assertSame([], $offlineReleaseRoutes,
            'Offline release manifests are served by the canonical Spring Boot writer; Laravel must not create a second release writer.');
    }
}
