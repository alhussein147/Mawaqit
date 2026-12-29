package com.hussein.mawaqit.presentation.onboarding.components

enum class PermissionState {
    NOT_REQUESTED,
    GRANTED,
    DENIED,
    PERMANENTLY_DENIED;

    val isGranted: Boolean get() = this == GRANTED
    val isDenied: Boolean get() = this == DENIED
    val isPermanentlyDenied: Boolean get() = this == PERMANENTLY_DENIED
    val isNotRequested: Boolean get() = this == NOT_REQUESTED

    fun resolve(granted: Boolean): PermissionState = when {
        granted -> GRANTED
        this == PERMANENTLY_DENIED -> PERMANENTLY_DENIED
        this == DENIED -> DENIED
        else -> NOT_REQUESTED
    }

    companion object {
        fun fromResult(granted: Boolean, permanentlyDenied: Boolean = false): PermissionState =
            when {
                granted -> GRANTED
                permanentlyDenied -> PERMANENTLY_DENIED
                else -> DENIED
            }
    }
}
