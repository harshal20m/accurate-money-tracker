package com.androidwalesir.accuratemoneytracker.ui.navigation

import kotlinx.serialization.Serializable

// Type-safe Navigation Compose routes. id = 0 means "create new".
@Serializable data object CalendarRoute
@Serializable data object AccountsRoute
@Serializable data object InsightsRoute
@Serializable data object MoreRoute
@Serializable data class AccountEditRoute(val id: Long = 0)
@Serializable data object CategoriesRoute
@Serializable data class CategoryEditRoute(val id: Long = 0, val parentId: Long = 0, val income: Boolean = false)
@Serializable data object SettingsRoute
/** One topic of the settings, a `SettingsTopic` by name. */
@Serializable data class SettingsTopicRoute(val topic: String, val backUpNow: Boolean = false)
@Serializable data class AccountDetailRoute(val id: Long)
@Serializable data object SearchRoute
/** "Your year in money", the story of one calendar year. */
@Serializable data class YearRoute(val year: Int)
@Serializable data class BudgetEditRoute(val id: Long = 0)
@Serializable data object RecurringRoute
@Serializable data class RecurringEditRoute(val id: Long = 0)
@Serializable data object ProjectsRoute
@Serializable data class ProjectDetailRoute(val id: Long)
@Serializable data class ProjectEditRoute(val id: Long = 0)
@Serializable data object LendingRoute
@Serializable data object LoanEditRoute
@Serializable data class LoanDetailRoute(val id: Long)
@Serializable data object HabitsRoute
@Serializable data object GoalsRoute
@Serializable data object SubscriptionsRoute
@Serializable data class HabitEditRoute(val id: Long = 0)
@Serializable data object ReviewRoute
@Serializable data object DetectionSettingsRoute
@Serializable data object ImportRoute
@Serializable data object AiSettingsRoute
@Serializable data object AnimationSettingsRoute
@Serializable data object ReminderSettingsRoute
@Serializable data object AboutRoute
@Serializable data object DesignRoute
@Serializable data object ClearDataRoute
@Serializable data object AiPlaygroundRoute
/** "Tell AI": describe entries in words; with a detection id, correct that detection. */
@Serializable data class SmartAddRoute(val detectionId: Long = 0)
