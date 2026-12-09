package com.neteinstein.wifidoctor.core.model

/**
 * Marks thin Android framework adapters that can only be exercised on a device.
 * Kover ignores annotated declarations when computing unit-test coverage.
 */
@Retention(AnnotationRetention.BINARY)
@Target(
    AnnotationTarget.CLASS,
    AnnotationTarget.FUNCTION,
    AnnotationTarget.FILE,
    AnnotationTarget.PROPERTY_GETTER,
)
annotation class ExcludeFromCoverage
