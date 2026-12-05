package com.geosnap.app.core.logic

import com.geosnap.app.core.model.AddressParts

/** One way to write an address everywhere: stamps, details, exports. Nothing is dropped silently. */
object AddressFormat {
    private fun String?.clean() = this?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * Full line: venue, street, area, city, district, state and PIN.
     * "Taj Mahal Palace, Prem J. Ramchandani Road, Colaba, Mumbai, Mumbai City District, Maharashtra 400001"
     */
    fun full(venue: String?, p: AddressParts?): String {
        val city = p?.city.clean()
        val district = p?.district.clean()?.takeUnless { city != null && (it.equals(city, true) || it.startsWith(city, true) && it.length <= city.length + 9) }
        val statePin = listOfNotNull(p?.state.clean(), p?.postcode.clean()).joinToString(" ").ifEmpty { null }
        return listOfNotNull(venue.clean(), p?.street.clean(), p?.area.clean(), city, district, statePin)
            .distinctBy { it.lowercase() }
            .joinToString(", ")
    }

    /** Short label for chips and titles: "Taj Mahal Palace, Mumbai" or "MG Road, Pune". */
    fun label(venue: String?, p: AddressParts?): String {
        val first = venue.clean() ?: p?.street.clean() ?: p?.area.clean()
        val second = p?.city.clean() ?: p?.district.clean() ?: p?.state.clean()
        return listOfNotNull(first, second).distinctBy { it.lowercase() }.joinToString(", ")
    }

    /** Fill the gaps in [a] from [b] (a venue's own address first, the street lookup second). */
    fun merge(a: AddressParts?, b: AddressParts?): AddressParts? {
        if (a == null) return b
        if (b == null) return a
        return AddressParts(
            street = a.street ?: b.street, area = a.area ?: b.area, city = a.city ?: b.city,
            district = a.district ?: b.district, state = a.state ?: b.state,
            postcode = a.postcode ?: b.postcode, country = a.country ?: b.country,
        )
    }
}
