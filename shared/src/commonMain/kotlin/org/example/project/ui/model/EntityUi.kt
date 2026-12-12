package org.example.project.ui.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class EntityCardUi(
    val id: String,
    val label: String,
    val description: String,
    val typeLabel: String?,
)

@Immutable
@Serializable
data class EntityDetailUi(
    val id: String,
    val label: String,
    val description: String,
    val aliases: List<String>,
    val claims: List<ClaimUi>,
    val enwikiTitle: String?,
)

@Immutable
@Serializable
data class ClaimUi(
    val propertyId: String,
    val values: List<ClaimValueUi>,
    val propertyLabel: String? = null,
)

@Immutable
@Serializable
sealed interface ClaimValueUi {
    @Serializable
    data class Link(val entityId: String, val label: String) : ClaimValueUi
    @Serializable
    data class Plain(val text: String) : ClaimValueUi
}
