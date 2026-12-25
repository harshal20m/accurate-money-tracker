package com.androidwalesir.accuratemoneytracker.ui.feature.addtx

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.androidwalesir.accuratemoneytracker.R
import com.androidwalesir.accuratemoneytracker.core.money.KeypadExpression

private val OPS = setOf(KeypadExpression.TIMES, KeypadExpression.MINUS, KeypadExpression.PLUS)

/**
 * Calculator keypad (+ − ×). The decimal key shows the locale's separator and is hidden for
 * currencies without minor units (JPY). Long-press ⌫ clears.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Keypad(minorUnits: Int, decimalSeparator: Char, onKey: (Char) -> Unit, onClear: () -> Unit, keyHeight: Dp = 52.dp) {
    val rows = listOf(
        listOf('7', '8', '9', KeypadExpression.TIMES),
        listOf('4', '5', '6', KeypadExpression.MINUS),
        listOf('1', '2', '3', KeypadExpression.PLUS),
        listOf(if (minorUnits > 0) '.' else null, '0', '⌫', null),
    )
    val backspace = stringResource(R.string.cd_backspace)
    val decimal = stringResource(R.string.cd_decimal)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    Box(Modifier.weight(1f).height(keyHeight)) {
                        if (k != null) {
                            val accent = k in OPS || k == '⌫'
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (accent) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(keyHeight)
                                    .combinedClickable(onClick = { onKey(k) }, onLongClick = if (k == '⌫') onClear else null)
                                    .testTag("key_$k")
                                    .semantics {
                                        role = Role.Button
                                        when (k) {
                                            '⌫' -> contentDescription = backspace
                                            '.' -> contentDescription = decimal
                                        }
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(if (k == '.') decimalSeparator.toString() else k.toString(), style = MaterialTheme.typography.titleLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
