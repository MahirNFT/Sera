package et.sera.nativeapp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

internal val seraPrimaryDestinations=listOf("Home","Videos","Explore","Marketplace","Inbox")
@Composable internal fun SeraVideoDestination(token:String,modifier:Modifier=Modifier){
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        SeraFluidPageHeading(stringResource(R.string.sera_nav_videos))
        SeraProfileVideos(token,null)
    }
}
@Composable internal fun SeraMarketplaceDestination(token:String,userId:String,modifier:Modifier=Modifier){
    var destination by rememberSaveable(userId){mutableStateOf("")}
    BackHandler(enabled=destination.isNotBlank()){destination=""}
    when(destination){
        "jobs"->Column(modifier.fillMaxSize()){
            TextButton(onClick={destination=""}){Text(stringResource(R.string.sera_nav_marketplace))}
            SeraNativeJobs(token,userId,Modifier.weight(1f))
        }
        "opportunities"->SeraOpportunities(token,userId,modifier,onBack={destination=""})
        else->Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            SeraFluidPageHeading(stringResource(R.string.sera_nav_marketplace))
            Surface(shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(8.dp)){
                    SeraFluidMenuRow(stringResource(R.string.jobs),stringResource(R.string.sera_nav_jobs_desc),Icons.Outlined.WorkOutline,"sera_market_jobs"){destination="jobs"}
                    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                    SeraFluidMenuRow(stringResource(R.string.explore_opportunities),stringResource(R.string.sera_nav_opportunities_desc),Icons.Outlined.StarBorder,"sera_market_opportunities"){destination="opportunities"}
                }
            }
        }
    }
}
