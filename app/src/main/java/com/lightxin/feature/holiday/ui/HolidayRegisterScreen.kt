package com.lightxin.feature.holiday.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lightxin.core.designsystem.component.LocalInDetailPane
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxBottomBar
import com.lightxin.core.designsystem.component.LxChoiceGroup
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxError
import com.lightxin.core.designsystem.component.LxField
import com.lightxin.core.designsystem.component.LxInlineErrorCard
import com.lightxin.core.designsystem.component.LxInput
import com.lightxin.core.designsystem.component.LxLoading
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPrimaryButton
import com.lightxin.core.designsystem.component.LxSelectRow
import com.lightxin.core.designsystem.component.LxTextArea
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxScreenContainerColor
import com.lightxin.core.designsystem.component.lxScreenWindowInsets

@Composable
fun HolidayRegisterScreen(
    holidayId: String,
    onSubmitSuccess: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HolidayRegisterViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val datePickerState = rememberHolidayDatePickerState()
    val error = uiState.error
    val scrollState = rememberScrollState()
    val pageTitle = uiState.holidayName.ifBlank { "节假日登记" }
    val inDetailPane = LocalInDetailPane.current
    val isWide = LocalLxWindowWidthClass.current != LxWindowWidthClass.Compact

    LaunchedEffect(holidayId) {
        if (holidayId.isNotBlank()) viewModel.load(holidayId)
    }

    LaunchedEffect(uiState.submitSuccess) {
        if (uiState.submitSuccess) {
            viewModel.consumeSubmitSuccess()
            onSubmitSuccess()
        }
    }

    // 日期选择结果回调
    LaunchedEffect(datePickerState.result) {
        datePickerState.result?.let { formatted ->
            when (datePickerState.editingField) {
                0 -> viewModel.updateStartDate(formatted)
                1 -> viewModel.updateEndDate(formatted)
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = lxScreenContainerColor(),
        contentWindowInsets = lxScreenWindowInsets(),
        topBar = {
            LxNavBar(
                onBack = onBack,
                title = pageTitle,
                collapsed = scrollState.value > 72,
            )
        },
        bottomBar = {
            if (!uiState.isLoading && !(error != null && uiState.holidayName.isBlank())) {
                LxBottomBar {
                    LxPrimaryButton(
                        text = if (uiState.isSubmitting) "正在提交…" else "提交登记",
                        onClick = viewModel::submit,
                        enabled = !uiState.isSubmitting,
                    )
                }
            }
        },
    ) { padding ->
        val content: @Composable () -> Unit = {
            when {
                uiState.isLoading -> LxLoading()
                error != null && uiState.holidayName.isBlank() -> LxError(
                    message = error,
                    onRetry = viewModel::retry,
                )
                else -> RegisterForm(
                    title = pageTitle,
                    uiState = uiState,
                    scrollState = scrollState,
                    datePickerState = datePickerState,
                    onStrokeChange = viewModel::updateStroke,
                    onReasonChange = viewModel::updateReason,
                    onDestinationChange = viewModel::updateDestination,
                    onUrgentPhoneChange = viewModel::updateUrgentPhone,
                )
            }
        }
        if (!inDetailPane && isWide) {
            LxContentContainer(modifier = Modifier.padding(padding)) { content() }
        } else {
            Box(modifier = Modifier.padding(padding).fillMaxSize()) { content() }
        }
    }

    // 两个 BottomSheet
    HolidayCalendarSheet(state = datePickerState)
    HolidayTimeSheet(state = datePickerState)
}

@Composable
private fun RegisterForm(
    title: String,
    uiState: HolidayRegisterUiState,
    scrollState: androidx.compose.foundation.ScrollState,
    datePickerState: HolidayDatePickerState,
    onStrokeChange: (String) -> Unit,
    onReasonChange: (String) -> Unit,
    onDestinationChange: (String) -> Unit,
    onUrgentPhoneChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp),
    ) {
        LxPageHeader(title = title)

        uiState.error?.let { error ->
            Spacer(modifier = Modifier.height(14.dp))
            LxInlineErrorCard(message = error)
        }

        LxField(label = "开始时间", required = true) {
            LxSelectRow(
                value = uiState.startDate,
                placeholder = "选择开始时间",
                onClick = { datePickerState.open(fieldIndex = 0, currentValue = uiState.startDate) },
            )
        }

        LxField(label = "结束时间", required = true) {
            LxSelectRow(
                value = uiState.endDate,
                placeholder = "选择结束时间",
                onClick = { datePickerState.open(fieldIndex = 1, currentValue = uiState.endDate) },
            )
        }

        if (uiState.strokeOptions.isNotEmpty()) {
            LxField(label = "离校 / 留校", required = true) {
                LxChoiceGroup(
                    options = uiState.strokeOptions.map { it.label to it.value },
                    selectedValue = uiState.stroke,
                    onSelect = onStrokeChange,
                )
            }
        }

        LxField(label = "事由") {
            LxTextArea(
                value = uiState.reason,
                onValueChange = onReasonChange,
                placeholder = "填写离校或留校事由",
            )
        }

        if (uiState.destinationEnabled) {
            LxField(label = "目的地") {
                LxInput(
                    value = uiState.destination,
                    onValueChange = onDestinationChange,
                    placeholder = "填写目的地",
                )
            }
        }

        if (uiState.urgentPhoneEnabled) {
            LxField(label = "紧急联系电话") {
                LxInput(
                    value = uiState.urgentPhone,
                    onValueChange = onUrgentPhoneChange,
                    placeholder = "填写紧急联系电话",
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
