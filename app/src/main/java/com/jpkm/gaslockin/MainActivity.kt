package com.jpkm.gaslockin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jpkm.gaslockin.ui.diagnostic.DiagnosticTestScreen
import com.jpkm.gaslockin.ui.diagnostic.DiagnosticTestViewModel
import com.jpkm.gaslockin.ui.navigation.AppStep
import com.jpkm.gaslockin.ui.navigation.SessionPickerDrawerContent
import com.jpkm.gaslockin.ui.navigation.SessionPickerViewModel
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
import com.jpkm.gaslockin.ui.theme.ThemeMode
import com.jpkm.gaslockin.ui.theme.ThemePreferenceStore
import com.jpkm.gaslockin.ui.units.UnitConfirmationScreen
import com.jpkm.gaslockin.ui.units.UnitConfirmationViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var themeMode by remember { mutableStateOf(ThemePreferenceStore.load(applicationContext)) }
            val useDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            GasLockInTheme(darkTheme = useDarkTheme) {
                var currentStep by rememberSaveable { mutableStateOf(AppStep.COURSE_SETUP) }
                var activeSessionId by rememberSaveable { mutableStateOf<Long?>(null) }
                var retakeReturnStep by rememberSaveable { mutableStateOf(AppStep.FORCE_MODE_CONTRACT) }

                val sessionPickerViewModel: SessionPickerViewModel = viewModel(
                    factory = SessionPickerViewModel.factory(applicationContext)
                )
                val inAppSessionViewModel: InAppSessionViewModel = viewModel(
                    factory = InAppSessionViewModel.factory(applicationContext)
                )
                val pickerUiState by sessionPickerViewModel.uiState.collectAsStateWithLifecycle()
                val inAppSessionUiState by inAppSessionViewModel.uiState.collectAsStateWithLifecycle()

                val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                val scope = rememberCoroutineScope()

                // Strict D7 lock isolation: drawer swipe and menu access are disabled while Step 9 is active.
                val isDrawerLocked = currentStep == AppStep.IN_APP_SESSION &&
                    (inAppSessionUiState.isSessionActive || inAppSessionUiState.isLoading)

                LaunchedEffect(isDrawerLocked) {
                    if (isDrawerLocked && drawerState.isOpen) {
                        drawerState.close()
                    }
                }

                LaunchedEffect(drawerState.isOpen, currentStep, inAppSessionUiState.session?.status) {
                    if (drawerState.isOpen || currentStep != AppStep.IN_APP_SESSION || !inAppSessionUiState.isSessionActive) {
                        sessionPickerViewModel.refreshSessions()
                    }
                }

                val openDrawer: () -> Unit = {
                    if (!isDrawerLocked) {
                        scope.launch { drawerState.open() }
                    }
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = !isDrawerLocked,
                    drawerContent = {
                        SessionPickerDrawerContent(
                            uiState = pickerUiState,
                            currentStep = currentStep,
                            activeSessionId = activeSessionId,
                            themeMode = themeMode,
                            onThemeModeChange = { nextMode ->
                                themeMode = nextMode
                                ThemePreferenceStore.save(applicationContext, nextMode)
                            },
                            onSelectStep = { step ->
                                currentStep = step
                                scope.launch { drawerState.close() }
                            },
                            onOpenSession = { sessionId ->
                                activeSessionId = sessionId
                                currentStep = AppStep.IN_APP_SESSION
                                scope.launch { drawerState.close() }
                            },
                            onRefresh = { sessionPickerViewModel.refreshSessions() }
                        )
                    }
                ) {
                    when (currentStep) {
                        AppStep.COURSE_SETUP -> {
                            val setupViewModel: CourseSetupViewModel = viewModel(
                                factory = CourseSetupViewModel.factory(applicationContext)
                            )
                            CourseSetupScreen(
                                viewModel = setupViewModel,
                                onContinueToUnits = { currentStep = AppStep.UNIT_CONFIRMATION },
                                onOpenDrawer = openDrawer
                            )
                        }

                        AppStep.UNIT_CONFIRMATION -> {
                            val unitViewModel: UnitConfirmationViewModel = viewModel(
                                factory = UnitConfirmationViewModel.factory(applicationContext)
                            )
                            UnitConfirmationScreen(
                                viewModel = unitViewModel,
                                onBack = { currentStep = AppStep.COURSE_SETUP },
                                onContinueToDiagnostic = { currentStep = AppStep.DIAGNOSTIC_TEST },
                                onOpenDrawer = openDrawer
                            )
                        }

                        AppStep.DIAGNOSTIC_TEST -> {
                            val diagnosticViewModel: DiagnosticTestViewModel = viewModel(
                                factory = DiagnosticTestViewModel.factory(applicationContext)
                            )
                            DiagnosticTestScreen(
                                viewModel = diagnosticViewModel,
                                onBack = { currentStep = AppStep.UNIT_CONFIRMATION },
                                onContinueToPrediction = { currentStep = AppStep.SCORE_PREDICTION },
                                onOpenDrawer = openDrawer
                            )
                        }

                        AppStep.SCORE_PREDICTION -> {
                            val predictionViewModel: ScorePredictionViewModel = viewModel(
                                factory = ScorePredictionViewModel.factory(applicationContext)
                            )
                            ScorePredictionScreen(
                                viewModel = predictionViewModel,
                                onBack = { currentStep = AppStep.DIAGNOSTIC_TEST },
                                onContinueToScorecard = { currentStep = AppStep.SCORECARD },
                                onOpenDrawer = openDrawer
                            )
                        }

                        AppStep.SCORECARD -> {
                            val scorecardViewModel: ScorecardViewModel = viewModel(
                                factory = ScorecardViewModel.factory(applicationContext)
                            )
                            ScorecardScreen(
                                viewModel = scorecardViewModel,
                                onBack = { currentStep = AppStep.SCORE_PREDICTION },
                                onContinueToStudyPlan = { currentStep = AppStep.STUDY_PLAN },
                                onOpenDrawer = openDrawer
                            )
                        }

                        AppStep.STUDY_PLAN -> {
                            val studyPlanViewModel: StudyPlanViewModel = viewModel(
                                factory = StudyPlanViewModel.factory(applicationContext)
                            )
                            StudyPlanScreen(
                                viewModel = studyPlanViewModel,
                                onBack = { currentStep = AppStep.SCORECARD },
                                onContinueToTeachingSession = { currentStep = AppStep.TEACHING_SESSION },
                                onOpenDrawer = openDrawer
                            )
                        }

                        AppStep.TEACHING_SESSION -> {
                            val teachingViewModel: TeachingSessionViewModel = viewModel(
                                factory = TeachingSessionViewModel.factory(applicationContext)
                            )
                            TeachingSessionScreen(
                                viewModel = teachingViewModel,
                                onBack = { currentStep = AppStep.STUDY_PLAN },
                                onContinueToForceMode = { currentStep = AppStep.FORCE_MODE_CONTRACT },
                                onOpenDrawer = openDrawer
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
                                },
                                onOpenDrawer = openDrawer
                            )
                        }

                        AppStep.IN_APP_SESSION -> {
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
                                onBackToCourseSetup = { currentStep = AppStep.COURSE_SETUP },
                                onOpenDrawer = openDrawer
                            )
                        }
                    }
                }
            }
        }
    }
}
