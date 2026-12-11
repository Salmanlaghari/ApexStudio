package com.apexstudio.app.ui.screens.community

import android.app.Activity
import android.content.Intent
import android.content.ContextWrapper
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.auth.AccountUser
import com.apexstudio.app.data.auth.AuthRepository
import com.apexstudio.app.data.auth.SignInResult
import com.apexstudio.app.data.social.SocialLink
import com.apexstudio.app.data.social.SocialLinks
import kotlinx.coroutines.launch

/**
 * Community sign-in gate (Prince, 11 Dec 2026): no guest access.
 * Opening Community without an account shows a clear sign-in screen;
 * immediately after sign-in our social options are shown once, then
 * Community opens.
 */
@Composable
fun CommunityGate(
    onBack: () -> Unit,
    content: @Composable (AccountUser) -> Unit
) {
    val auth = remember { AuthRepository() }
    val account by auth.accountFlow().collectAsState(initial = auth.currentUser())
    var justSignedIn by remember { mutableStateOf(false) }
    val user = account
    when {
        user == null || !user.isSignedIn -> SignInScreen(
            auth = auth,
            onBack = onBack,
            onSignedIn = { justSignedIn = true }
        )
        justSignedIn -> SocialLinksPanel(
            user = user,
            onContinue = { justSignedIn = false }
        )
        else -> content(user)
    }
}

@Composable
private fun SignInScreen(auth: AuthRepository, onBack: () -> Unit, onSignedIn: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        IconButton(onClick = onBack) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
        }
        Spacer(Modifier.height(24.dp))
        Icon(
            Icons.Default.AccountCircle, contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Community ke liye sign in karo",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Sign in with Google to see templates, effects and colour " +
                "looks from ApexStudio creators — and to share your own.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            enabled = !busy,
            onClick = {
                val activity = generateSequence(context) {
                    (it as? ContextWrapper)?.baseContext
                }.filterIsInstance<Activity>().firstOrNull()
                if (activity == null) {
                    error = "Sign-in could not start. Please try again."
                    return@Button
                }
                busy = true
                error = null
                scope.launch {
                    when (val r = auth.signInWithGoogle(activity)) {
                        is SignInResult.Ok -> onSignedIn()
                        is SignInResult.Error -> error = r.message
                        SignInResult.Cancelled -> Unit
                    }
                    busy = false
                }
            }
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.size(10.dp))
            }
            Text("Sign in with Google", fontWeight = FontWeight.SemiBold)
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Shown once, immediately after sign-in: follow ApexStudio everywhere. */
@Composable
fun SocialLinksPanel(user: AccountUser, onContinue: () -> Unit) {
    val context = LocalContext.current
    var links by remember { mutableStateOf(SocialLinks.defaults) }
    LaunchedEffect(Unit) { links = SocialLinks.load() }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            "Welcome, ${user.displayName}!",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Follow ApexStudio — new templates, songs and packs land here first.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(links, key = { it.key }) { link ->
                SocialCard(link) {
                    if (link.isReady) {
                        val opened = runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(link.url))
                            )
                        }.isSuccess
                        if (!opened) {
                            Toast.makeText(
                                context,
                                "Could not open ${link.label}. Link: ${link.url}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            onClick = onContinue
        ) { Text("Open Community", fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun SocialCard(link: SocialLink, onOpen: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(link.label, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium)
                Text(
                    if (link.isReady) link.subtitle else "Link jald aa raha hai",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (link.isReady) {
                Icon(Icons.Default.OpenInNew, contentDescription = "Open ${link.label}")
            }
        }
    }
}

/** Account row for the Community header: who is signed in + sign out. */
@Composable
fun AccountHeader(user: AccountUser, onSignedOut: () -> Unit) {
    val context = LocalContext.current
    val auth = remember { AuthRepository() }
    val scope = rememberCoroutineScope()
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.AccountCircle, contentDescription = null,
            tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.size(8.dp))
        Text(
            user.displayName,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
        TextButton(onClick = {
            scope.launch {
                auth.signOut(context)
                onSignedOut()
            }
        }) { Text("Sign out") }
    }
}
