package com.jpkm.gaslockin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jpkm.gaslockin.ui.diagnostic.DiagnosticTestScreen
import com.jpkm.gaslockin.ui.diagnostic.DiagnosticTestViewModel
import com.jpkm.gaslockin.ui.plan.StudyPlanScreen
import com.jpkm.gaslockin.ui.plan.StudyPlanViewModel
import com.jpkm.gaslockin.ui.prediction.ScorePredictionScreen
import com.jpkm.gaslockin.ui.prediction.ScorePredictionViewModel
import com.jpkm.gaslockin.ui.retake.RetakeScreen
import com.jpkm.gaslockin.ui.retake.RetakeViewModel
import com.jpkm.gaslockin.ui.scorecard.ScorecardScreen
import com.jpkm.gaslockin.ui.scorecard.ScorecardViewModel
import com.jpkm.gaslockin.ui.session.ForceModeContractScreen
import com.jpkm.gaslockin.ui.session.ForceModeContractViewModel
import com.jpkm.gaslockin.ui.session.InAppSessionScreen
import com.jpkm.gaslockin.ui.session.InAppSessionViewModel
import com.jpkm.gaslockin.ui.setup.CourseSetupScreen
import com.jpkm.gaslockin.ui.setup.CourseSetupViewModel
import com.jpkm.gaslockin.ui.teaching.TeachingSessionScreen
import com.jpkm.gaslockin.ui.teaching.TeachingSessionViewModel
import com.jpkm.gaslockin.ui.theme.GasLockInTheme
import com.jpkm.gaslockin.ui.units.UnitConfirmationScreen
import com.jpkm.gaslockin.ui.units.UnitConfirmationViewModel

private enum class AppStep {
    COURSE_SETUP,
    UNIT_CONFIRMATION,
    DIAGNOSTIC_TEST,
    SCORE_PREDICTION,
    SCORECARD,
    STUDY_PLAN,
    TEACHING_SESSION,
    FORCE_MODE_CONTRACT,
    IN_APP_SESSION,
    RETAKE_RESULT
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GasLockInTheme {
                var currentStep by rememberSaveable { mutableStateOf(AppStep.COURSE_SETUP) }
                var activeSessionId by rememberSaveable { mutableStateOf<Long?>(null) }
                var retakeReturnStep by rememberSaveable { mutableStateOf(AppStep.FORCE_MODE_CONTRACT) }

                when (currentStep) {
                    AppStep.COURSE_SETUP -> {
                        val setupViewModel: CourseSetupViewModel = viewModel(
                            factory = CourseSetupViewModel.factory(applicationContext)
                        )
                        CourseSetupScreen(
                            viewModel = setupViewModel,
                            onContinueToUnits = { currentStep = AppStep.UNIT_CONFIRMATION }
                        )
                    }

                    AppStep.UNIT_CONFIRMATION -> {
                        val unitViewModel: UnitConfirmationViewModel = viewModel(
                            factory = UnitConfirmationViewModel.factory(applicationContext)
                        )
                        UnitConfirmationScreen(
                            viewModel = unitViewModel,
                            onBack = { currentStep = AppStep.COURSE_SETUP },
                            onContinueToDiagnostic = { currentStep = AppStep.DIAGNOSTIC_TEST }
                        )
                    }

                    AppStep.DIAGNOSTIC_TEST -> {
                        val diagnosticViewModel: DiagnosticTestViewModel = viewModel(
                            factory = DiagnosticTestViewModel.factory(applicationContext)
                        )
                        DiagnosticTestScreen(
                            viewModel = diagnosticViewModel,
                            onBack = { currentStep = AppStep.UNIT_CONFIRMATION },
                            onContinueToPrediction = { currentStep = AppStep.SCORE_PREDICTION }
                        )
                    }

                    AppStep.SCORE_PREDICTION -> {
                        val predictionViewModel: ScorePredictionViewModel = viewModel(
                            factory = ScorePredictionViewModel.factory(applicationContext)
                        )
                        ScorePredictionScreen(
                            viewModel = predictionViewModel,
                            onBack = { currentStep = AppStep.DIAGNOSTIC_TEST },
                            onContinueToScorecard = { currentStep = AppStep.SCORECARD }
                        )
                    }

                    AppStep.SCORECARD -> {
                        val scorecardViewModel: ScorecardViewModel = viewModel(
                            factory = ScorecardViewModel.factory(applicationContext)
                        )
                        ScorecardScreen(
                            viewModel = scorecardViewModel,
                            onBack = { currentStep = AppStep.SCORE_PREDICTION },
                            onContinueToStudyPlan = { currentStep = AppStep.STUDY_PLAN }
                        )
                    }

                    AppStep.STUDY_PLAN -> {
                        val studyPlanViewModel: StudyPlanViewModel = viewModel(
                            factory = StudyPlanViewModel.factory(applicationContext)
                        )
                        StudyPlanScreen(
                            viewModel = studyPlanViewModel,
                            onBack = { currentStep = AppStep.SCORECARD },
                            onContinueToTeachingSession = { currentStep = AppStep.TEACHING_SESSION }
                        )
                    }

                    AppStep.TEACHING_SESSION -> {
                        val teachingViewModel: TeachingSessionViewModel = viewModel(
                            factory = TeachingSessionViewModel.factory(applicationContext)
                        )
                        TeachingSessionScreen(
                            viewModel = teachingViewModel,
                            onBack = { currentStep = AppStep.STUDY_PLAN },
                            onContinueToForceMode = { currentStep = AppStep.FORCE_MODE_CONTRACT }
                        )
                    }

                    AppStep.FORCE_MODE_CONTRACT -> {
                        val forceModeViewModel: ForceModeContractViewModel = viewModel(
                            factory = ForceModeContractViewModel.factory(applicationContext)
                        )
                        ForceModeContractScreen(
                            viewModel = forceModeViewModel,
                            onBack = { currentStep = AppStep.TEACHING_SESSION },
                            onStartInAppSession = { sessionId ->
                                activeSessionId = sessionId
                                currentStep = AppStep.IN_APP_SESSION
                            },
                            onContinueToRetake = {
                                retakeReturnStep = AppStep.FORCE_MODE_CONTRACT
                                currentStep = AppStep.RETAKE_RESULT
                            }
                        )
                    }

                    AppStep.IN_APP_SESSION -> {
                        val inAppSessionViewModel: InAppSessionViewModel = viewModel(
                            factory = InAppSessionViewModel.factory(applicationContext)
                        )
                        InAppSessionScreen(
                            viewModel = inAppSessionViewModel,
                            sessionId = activeSessionId,
                            onBackToContract = { currentStep = AppStep.FORCE_MODE_CONTRACT },
                            onContinueToRetake = {
                                retakeReturnStep = AppStep.IN_APP_SESSION
                                currentStep = AppStep.RETAKE_RESULT
                            }
                        )
                    }

                    AppStep.RETAKE_RESULT -> {
                        val retakeViewModel: RetakeViewModel = viewModel(
                            factory = RetakeViewModel.factory(applicationContext)
                        )
                        RetakeScreen(
                            viewModel = retakeViewModel,
                            onBack = { currentStep = retakeReturnStep },
                            onBackToCourseSetup = { currentStep = AppStep.COURSE_SETUP }
                        )
                    }
                }
            }
        }
    }
}
