package core.data.prefs

/**
 * Every stored Launchable customization with every pack Custom icon, read together in one
 * transaction so the two never pair a new choice in one table with an old one in the other.
 */
data class LaunchableCustomizations(
    val customizations: List<LaunchableCustomization> = emptyList(),
    val packCustomIcons: List<LaunchablePackCustomIconRecord> = emptyList()
) {
    /** Every Launchable key with a customization or a pack Custom icon. */
    val keys: Set<String>
        get() = customizations.mapTo(mutableSetOf()) { customization: LaunchableCustomization -> customization.key } +
            packCustomIcons.mapTo(mutableSetOf()) { record: LaunchablePackCustomIconRecord -> record.key }
}
