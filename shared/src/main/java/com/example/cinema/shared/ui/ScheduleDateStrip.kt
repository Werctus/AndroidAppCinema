package com.example.cinema.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val ScheduleCyan = Color(0xFF06D6E8)

@Composable
fun ScheduleDateStrip(
    month: String,
    modifier: Modifier = Modifier,
    allDaysSelected: Boolean = false,
    onAllDaysSelected: (() -> Unit)? = null,
    days: @Composable () -> Unit
) {
    Surface(
        color = Color(0xFF09090B),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(month, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                if (onAllDaysSelected != null) {
                    val shape = RoundedCornerShape(12.dp)
                    Surface(
                        color = if (allDaysSelected) ScheduleCyan else Color(0xFF1C1C20),
                        shape = shape,
                        modifier = Modifier.clip(shape).selectable(
                            selected = allDaysSelected,
                            role = Role.Tab,
                            onClick = onAllDaysSelected
                        )
                    ) {
                        Text(
                            text = "Все дни",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (allDaysSelected) Color.Black else Color(0xFF9E9EA4),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            days()
        }
    }
}

@Composable
fun ScheduleDateTile(
    weekday: String,
    dayOfMonth: String,
    selected: Boolean,
    onClick: () -> Unit,
    dateDescription: String? = null
) {
    val shape = RoundedCornerShape(14.dp)
    val highlight = if (selected) ScheduleCyan else Color.Transparent
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(shape)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .semantics { dateDescription?.let { contentDescription = it } }
    ) {
        Box(
            modifier = Modifier.width(56.dp).clip(shape).background(highlight).padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = weekday,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (selected) Color.Black else Color(0xFF8E8E93)
                )
                Text(
                    text = dayOfMonth,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) Color.Black else Color(0xFFA0A0A6)
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.width(26.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(highlight))
    }
}
