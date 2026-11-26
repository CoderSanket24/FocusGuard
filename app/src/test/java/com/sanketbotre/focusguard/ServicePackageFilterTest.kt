package com.sanketbotre.focusguard

import com.sanketbotre.focusguard.engine.ServicePackageFilter
import com.sanketbotre.focusguard.reconnaissance.TargetAppSignatures
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServicePackageFilterTest {

    @Test
    fun `returns sorted package array when apps are enabled`() {
        val packages = setOf(
            TargetAppSignatures.LinkedIn.PACKAGE_NAME,
            TargetAppSignatures.YouTube.PACKAGE_NAME
        )

        val result = ServicePackageFilter.buildPackageNamesArray(packages)

        assertArrayEquals(
            arrayOf(
                TargetAppSignatures.YouTube.PACKAGE_NAME,
                TargetAppSignatures.LinkedIn.PACKAGE_NAME
            ),
            result
        )
    }

    @Test
    fun `returns single package array when only one app is toggled on`() {
        val result = ServicePackageFilter.buildPackageNamesArray(
            setOf(TargetAppSignatures.YouTube.PACKAGE_NAME)
        )

        assertArrayEquals(arrayOf(TargetAppSignatures.YouTube.PACKAGE_NAME), result)
    }

    @Test
    fun `returns non-empty dormant sentinel array when all apps are toggled off`() {
        val result = ServicePackageFilter.buildPackageNamesArray(emptySet())

        assertTrue("packageNames array must never be empty to avoid listening to all apps", result.isNotEmpty())
        assertArrayEquals(arrayOf(ServicePackageFilter.DORMANT_PACKAGE_NAME), result)
    }
}
