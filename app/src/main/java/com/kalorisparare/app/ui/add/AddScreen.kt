package com.kalorisparare.app.ui.add

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kalorisparare.app.R
import com.kalorisparare.app.ui.common.BackHeader

@Composable
fun AddScreen(onMeal: () -> Unit, onRecipe: () -> Unit, onExercise: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BackHeader(stringResource(R.string.add_entry), onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Choice(R.drawable.ic_meal, R.string.add_meal, R.string.add_meal_help, onMeal)
            Choice(R.drawable.ic_recipe, R.string.recipe, R.string.add_recipe_help, onRecipe)
            Choice(R.drawable.ic_exercise, R.string.exercise, R.string.add_exercise_help, onExercise)
        }
    }
}

@Composable
private fun Choice(@DrawableRes icon: Int, @StringRes title: Int, @StringRes help: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(40.dp))
            Column(Modifier.padding(start = 20.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(help), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
