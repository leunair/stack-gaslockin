package com.jpkm.gaslockin.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface StudyPlanDao {
    @Query("SELECT * FROM study_plans WHERE courseId = 1 ORDER BY generatedAtMillis DESC, id DESC LIMIT 1")
    suspend fun getLatestPlan(): PlanEntity?

    @Query("SELECT * FROM plan_days WHERE planId = :planId ORDER BY sortOrder ASC, id ASC")
    suspend fun getPlanDays(planId: Long): List<PlanDayEntity>

    @Insert
    suspend fun insertPlan(plan: PlanEntity): Long

    @Insert
    suspend fun insertPlanDays(days: List<PlanDayEntity>): List<Long>

    @Query("UPDATE plan_days SET isCompleted = :isCompleted WHERE id = :dayId")
    suspend fun updatePlanDayCompleted(dayId: Long, isCompleted: Boolean)

    @Query("UPDATE plan_days SET isCompleted = :isCompleted WHERE planId = :planId AND unitId = :unitId")
    suspend fun updateUnitPlanDaysCompleted(planId: Long, unitId: Long, isCompleted: Boolean)

    @Query("DELETE FROM plan_days WHERE courseId = 1")
    suspend fun deleteAllPlanDays()

    @Query("DELETE FROM study_plans WHERE courseId = 1")
    suspend fun deleteAllPlans()

    @Transaction
    suspend fun replaceActivePlan(
        plan: PlanEntity,
        days: List<PlanDayEntity>
    ): Pair<PlanEntity, List<PlanDayEntity>> {
        deleteAllPlanDays()
        deleteAllPlans()
        val newPlanId = insertPlan(plan)
        val savedPlan = plan.copy(id = newPlanId)
        val daysWithPlanId = days.map { it.copy(planId = newPlanId) }
        val insertedIds = if (daysWithPlanId.isNotEmpty()) {
            insertPlanDays(daysWithPlanId)
        } else {
            emptyList()
        }
        val savedDays = daysWithPlanId.mapIndexed { index, day ->
            day.copy(id = insertedIds.getOrElse(index) { day.id })
        }
        return savedPlan to savedDays
    }
}
