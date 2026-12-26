package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ReminderTaskEntity
import com.example.data.SkillEntity
import com.example.data.SubAgentStep
import com.example.service.ReminderScheduler
import com.example.service.WhatsAppMessageRecord
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalOmniTokens
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonRose

@Composable
fun TasksSkillsScreen(
    agentSteps: List<SubAgentStep>,
    skills: List<SkillEntity>,
    remindersTasks: List<ReminderTaskEntity> = emptyList(),
    waMessages: List<WhatsAppMessageRecord> = emptyList(),
    waAutoReplyEnabled: Boolean = true,
    waGroupAutoReply: Boolean = false,
    hasNotificationAccess: Boolean = false,
    onAddReminder: (String, Boolean) -> Unit = { _, _ -> },
    onToggleReminderDone: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteReminder: (Long) -> Unit = {},
    onSetWaAutoReply: (Boolean) -> Unit = {},
    onSetWaGroupAutoReply: (Boolean) -> Unit = {},
    onSummarizeWaGroups: () -> Unit = {},
    onClearWaMessages: () -> Unit = {},
    onOpenNotificationAccess: () -> Unit = {},
    onRunGoal: (String) -> Unit,
    onToggleSkill: (String, Boolean) -> Unit,
    onAddSkill: (String, String, String) -> Unit,
    onDeleteSkill: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOmniTokens.current
    var goalInput by remember { mutableStateOf("") }
    var reminderInput by remember { mutableStateOf("") }
    var newSkillName by remember { mutableStateOf("") }
    var newSkillDesc by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "টাস্ক, WhatsApp অটোমেশন ও স্কিলস",
            style = MaterialTheme.typography.titleLarge,
            color = tokens.textPrimary,
            modifier = Modifier.padding(top = 8.dp)
        )

        // WhatsApp Automation & Group Summary Card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Chat, contentDescription = null, tint = NeonEmerald)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("WhatsApp অটোমেশন (${waMessages.size})", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                    }
                    if (!hasNotificationAccess) {
                        OutlinedButton(onClick = onOpenNotificationAccess) {
                            Text("Enable")
                        }
                    }
                }
                Text(
                    if (hasNotificationAccess) {
                        "নোটিফিকেশন রিডার চালু আছে — মেসেজ এলে পড়া, অটো-রিপ্লাই ও গ্রুপ সামারি দিতে প্রস্তুত।"
                    } else {
                        "WhatsApp মেসেজ পড়তে ও অটো-রিপ্লাই দিতে 'Notification Reader' চালু করো।"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("পার্সোনাল অটো-রিপ্লাই", color = tokens.textPrimary)
                    Switch(
                        checked = waAutoReplyEnabled,
                        onCheckedChange = onSetWaAutoReply,
                        modifier = Modifier.testTag("wa_auto_reply_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("গ্রুপ অটো-রিপ্লাই", color = tokens.textPrimary)
                    Switch(
                        checked = waGroupAutoReply,
                        onCheckedChange = onSetWaGroupAutoReply
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSummarizeWaGroups,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("wa_group_summary_button")
                    ) {
                        Text("গ্রুপ সামারি দাও")
                    }
                    OutlinedButton(onClick = onClearWaMessages) {
                        Text("ক্লিয়ার")
                    }
                }
                waMessages.take(4).forEach { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.bgTop.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, tokens.cardBorder, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                if (msg.isGroup && msg.groupName.isNotBlank()) "[${msg.groupName}] ${msg.sender}" else msg.sender,
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accentTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                msg.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Real Alarms, Reminders & Daily Tasks Card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Alarm, contentDescription = null, tint = tokens.accentPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("এলার্ম, রিমাইন্ডার ও টাস্ক (${remindersTasks.count { !it.isDone }})", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                }
                OutlinedTextField(
                    value = reminderInput,
                    onValueChange = { reminderInput = it },
                    placeholder = { Text("যেমন: সকাল ৭টায় উঠতে হবে / ১০ মিনিট পর ওষুধ") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reminder_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (reminderInput.isNotBlank()) {
                                onAddReminder(reminderInput, false)
                                reminderInput = ""
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_reminder_button")
                    ) {
                        Text("+ রিমাইন্ডার")
                    }
                    OutlinedButton(
                        onClick = {
                            if (reminderInput.isNotBlank()) {
                                onAddReminder(reminderInput, true)
                                reminderInput = ""
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_alarm_button")
                    ) {
                        Text("+ এলার্ম")
                    }
                }
                remindersTasks.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.bgTop.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, tokens.cardBorder, RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = item.isDone,
                                onCheckedChange = { onToggleReminderDone(item.id, it) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (item.isDone) tokens.textSecondary else tokens.textPrimary
                                )
                                Text(
                                    "${if (item.isAlarm) "Alarm" else "Reminder"} • ${ReminderScheduler.formatTime(item.triggerAtMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentTertiary
                                )
                            }
                            IconButton(onClick = { onDeleteReminder(item.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete reminder", tint = NeonRose)
                            }
                        }
                    }
                }
            }
        }

        // Multi-Agent Goal Orchestrator
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Hub, contentDescription = null, tint = tokens.accentTertiary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Multi-Agent Task Orchestrator", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                }
                OutlinedTextField(
                    value = goalInput,
                    onValueChange = { goalInput = it },
                    placeholder = { Text("যেমন: ক্লায়েন্টের জন্য ফলো-আপ মেইল ও HTML রিপোর্ট বানাও") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agent_goal_input")
                )
                Button(
                    onClick = {
                        if (goalInput.isNotBlank()) onRunGoal(goalInput)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("run_orchestrator_button")
                ) {
                    Text("প্ল্যান তৈরি ও রান করো")
                }

                agentSteps.forEach { step ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.bgTop.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, tokens.cardBorder, RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${step.roleEmoji} ${step.agentName}", style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                                Text(step.status, style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                            }
                            Text(step.taskTitle, style = MaterialTheme.typography.bodyMedium, color = tokens.accentTertiary)
                            Text(step.detail, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                        }
                    }
                }
            }
        }

        // Skills & Plugins Store
        Text("স্কিলস ও প্লাগইন স্টোর (${skills.count { it.isEnabled }} সক্রিয়)", style = MaterialTheme.typography.titleMedium, color = tokens.textSecondary)

        skills.forEach { skill ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(skill.name, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                        Text(skill.description, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                        Text(skill.category, style = MaterialTheme.typography.labelSmall, color = tokens.accentTertiary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (skill.isCustom) {
                            IconButton(onClick = { onDeleteSkill(skill.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete skill", tint = tokens.textSecondary)
                            }
                        }
                        Switch(
                            checked = skill.isEnabled,
                            onCheckedChange = { onToggleSkill(skill.id, it) }
                        )
                    }
                }
            }
        }

        // Add Custom Skill Dynamically
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("নতুন কাস্টম স্কিল যোগ করো", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                OutlinedTextField(
                    value = newSkillName,
                    onValueChange = { newSkillName = it },
                    label = { Text("Skill Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newSkillDesc,
                    onValueChange = { newSkillDesc = it },
                    label = { Text("কাজ কী করবে?") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (newSkillName.isNotBlank()) {
                            onAddSkill(newSkillName, newSkillDesc, "Custom")
                            newSkillName = ""
                            newSkillDesc = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_skill_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Skill")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("স্কিল যুক্ত করো")
                }
            }
        }
    }
}
