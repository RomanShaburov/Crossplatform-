package org.example.project.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class WikidataEntity(
    val id: String,
    val label: String,
    val description: String,
    val aliases: List<String>,
    val claims: Map<String, List<ClaimValue>>,
    val enwikiTitle: String?,
)

@Serializable
sealed interface ClaimValue {
    @Serializable
    data class Item(val id: String) : ClaimValue

    @Serializable
    data class Time(val time: String, val precision: Int) : ClaimValue

    @Serializable
    data class Quantity(val amount: String) : ClaimValue

    @Serializable
    data class Text(val value: String) : ClaimValue
}
