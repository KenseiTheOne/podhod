package dev.podhod.app.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.podhod.app.R
import dev.podhod.app.domain.Exercise
import dev.podhod.app.ui.Nav
import dev.podhod.app.ui.common.appViewModel
import dev.podhod.app.ui.system.Exo2
import dev.podhod.app.ui.system.FieldShape
import dev.podhod.app.ui.system.SystemTextField
import dev.podhod.app.ui.system.SystemTheme
import dev.podhod.app.ui.system.SystemTopBar
import dev.podhod.app.ui.system.caps

@Composable
fun ExercisePickerRoute(nav: Nav) {
    val vm = appViewModel { ExercisePickerViewModel(it.workoutRepository) }
    val state by vm.state.collectAsStateWithLifecycle()
    ExercisePickerScreen(
        state = state,
        onQueryChange = vm::setQuery,
        onPick = nav::returnPickedExercise,
        onCreate = { vm.create(nav::returnPickedExercise) },
        onBack = nav::back,
    )
}

@Composable
fun ExercisePickerScreen(
    state: ExercisePickerState,
    onQueryChange: (String) -> Unit,
    onPick: (exerciseId: String) -> Unit,
    onCreate: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SystemTheme.colors
    Column(modifier.fillMaxSize()) {
        SystemTopBar(
            title = stringResource(R.string.picker_title),
            backDescription = stringResource(R.string.picker_back),
            onBack = onBack,
        )
        SystemTextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
            placeholder = stringResource(R.string.picker_search),
            description = stringResource(R.string.picker_search),
            imeAction = if (state.createName != null && state.exercises.isEmpty()) ImeAction.Done else ImeAction.Search,
            onImeAction = { if (state.createName != null && state.exercises.isEmpty()) onCreate() },
            leading = { Icon(SearchIcon, contentDescription = null, modifier = Modifier.size(20.dp), tint = c.muted) },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
        ) {
            state.createName?.let { name ->
                item(key = "create") { CreateRow(name, onCreate) }
            }
            if (!state.loading && state.catalogEmpty && state.query.isBlank()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.picker_empty),
                        Modifier.padding(vertical = 12.dp),
                        style = SystemTheme.type.bodySmall,
                        color = c.muted,
                    )
                }
            }
            items(state.exercises, key = { it.id }) { exercise -> ExerciseRow(exercise) { onPick(exercise.id) } }
        }
    }
}

private val CreateStyle = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.08.em)

@Composable
private fun CreateRow(name: String, onClick: () -> Unit) {
    val c = SystemTheme.colors
    Box(
        modifier = Modifier
            .padding(bottom = 6.dp)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(FieldShape)
            .background(c.soft)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Only the frame text is in caps; the user's own spelling of the name is kept.
        val text = stringResource(R.string.picker_create, name)
        val prefix = text.substringBefore('«')
        Text(caps(prefix) + text.removePrefix(prefix), style = CreateStyle, color = c.accentText)
    }
}

@Composable
private fun ExerciseRow(exercise: Exercise, onClick: () -> Unit) {
    val c = SystemTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .drawBehind {
                val w = 1.dp.toPx()
                drawLine(c.fieldBorder, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(6.dp)
                .rotate(45f)
                .background(c.accentText),
        )
        Text(exercise.name, Modifier.weight(1f), style = SystemTheme.type.body, color = c.text)
        Text("›", style = TextStyle(fontFamily = Exo2, fontWeight = FontWeight.Bold, fontSize = 18.sp), color = c.accentText)
    }
}

private val SearchIcon: ImageVector = ImageVector.Builder("Search", 24.dp, 24.dp, 24f, 24f).apply {
    listOf("M4 11a7 7 0 1 0 14 0a7 7 0 1 0 -14 0", "M20 20l-4 -4").forEach {
        addPath(
            pathData = addPathNodes(it),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
        )
    }
}.build()
