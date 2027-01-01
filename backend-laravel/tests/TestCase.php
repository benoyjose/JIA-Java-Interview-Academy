<?php

namespace Tests;

use Illuminate\Foundation\Testing\TestCase as BaseTestCase;
use Illuminate\Contracts\Console\Kernel;

abstract class TestCase extends BaseTestCase
{
    public function createApplication()
    {
        $app = require __DIR__.'/../bootstrap/app.php';
        $app->make(Kernel::class)->bootstrap();

        // Several feature tests drop and recreate tables. Refuse to run
        // against anything that is not clearly a throwaway test database.
        $database = (string) $app['config']->get('database.connections.pgsql.database');
        if (! str_ends_with($database, '_test')) {
            throw new \RuntimeException(
                "Refusing to run tests against database '{$database}': name must end in _test."
            );
        }

        return $app;
    }
}
