package com.apexstudio.app.ui.screens.community

import android.app.Activity
import android.content.Intent
import android.content.ContextWrapper
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.auth.AccountUser
import com.apexstudio.app.data.auth.AuthRepository
import com.apexstudio.app.data.auth.AuthValidation
import com.apexstudio.app.data.auth.SignInResult
import com.apexstudio.app.data.social.SocialLink
import com.apexstudio.app.data.social.SocialLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val APEX_PRIVACY_URL =
    "https://salmanlaghari.github.io/apexstudio/privacy/"

/**
 * CapCut-style sign-in (Prince, 21 Dec 2026): clean white screen,
 * X top-left, Help top-right, ApexStudio logo in the centre and
 * pill options — Google, email, Facebook. Every option is real:
 * Google via Credential Manager, email/password via Firebase Auth,
 * Facebook via the Facebook Android SDK where the user signs in
 * himself (setup-pending message until the Meta app config exists). Browse stays open to everyone; this screen appears
 * only when a signed-out user tries to USE something. Immediately
 * after sign-in our social options are shown once, then the
 * pending action continues.
 */
@Composable
fun SignInScreen(auth: AuthRepository, onBack: () -> Unit, onSignedIn: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Which provider is running: "google" / "email" / "facebook" / "reset".
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var showEmail by remember { mutableStateOf(false) }
    var createMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    fun activity(): Activity? = generateSequence(context) {
        (it as? ContextWrapper)?.baseContext
    }.filterIsInstance<Activity>().firstOrNull()

    fun handle(result: SignInResult) {
        when (result) {
            is SignInResult.Ok -> onSignedIn()
            is SignInResult.Error -> error = result.message
            SignInResult.Cancelled -> Unit
        }
        busy = null
    }

    val scrollState = rememberScrollState()
    // Errors used to render below the Facebook button, hidden behind
    // the keyboard — tapping Create account looked like "kuch nahi
    // hua". They now render right under the form and we scroll to
    // them so every tap gives visible feedback.
    LaunchedEffect(error, info) {
        if (error != null || info != null) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    // No provider exception may crash the screen or leave a spinner
    // running forever (the Facebook OAuth crash, 21 Dec 2026).
    fun launchAuth(provider: String, block: suspend () -> SignInResult) {
        busy = provider; error = null; info = null
        scope.launch {
            try {
                handle(block())
            } catch (e: CancellationException) {
                busy = null
                throw e
            } catch (e: Exception) {
                error = "Sign-in nahi ho saka. Internet check karke " +
                    "dobara try karo."
                busy = null
            }
        }
    }

    fun openUrl(url: String) {
        val opened = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.isSuccess
        if (!opened) {
            Toast.makeText(context, "Browser nahi khula. Link: $url",
                Toast.LENGTH_LONG).show()
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
        Column(
            modifier = Modifier.fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Default.Close, contentDescription = "Close",
                        tint = Color(0xFF444444)
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { openUrl(APEX_PRIVACY_URL) }) {
                    Text("Help", color = Color(0xFF888888), fontSize = 16.sp)
                }
            }

            Spacer(Modifier.height(56.dp))

            // ApexStudio mark (our own, not CapCut's logo).
            Box(
                modifier = Modifier.align(Alignment.CenterHorizontally)
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "A", color = Color.White, fontSize = 40.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "ApexStudio",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                color = Color.Black, fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Browsing is free for everyone. Sign in to download and " +
                    "use templates, effects and colour looks — and to " +
                    "share your own.",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                color = Color(0xFF666666),
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(Modifier.height(40.dp))

            SignInPillButton(
                label = "Sign in with Google",
                busy = busy == "google",
                enabled = busy == null,
                icon = {
                    Text(
                        "G", color = Color(0xFF4285F4), fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                },
                onClick = {
                    val act = activity()
                    if (act == null) {
                        error = "Sign-in could not start. Please try again."
                    } else {
                        launchAuth("google") { auth.signInWithGoogle(act) }
                    }
                }
            )
            Spacer(Modifier.height(14.dp))
            SignInPillButton(
                label = "Sign in with email",
                busy = false,
                enabled = busy == null,
                icon = {
                    Icon(
                        Icons.Default.Email, contentDescription = null,
                        tint = Color.Black, modifier = Modifier.size(22.dp)
                    )
                },
                onClick = { showEmail = !showEmail; error = null; info = null }
            )

            if (showEmail) {
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email
                    )
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password
                    ),
                    trailingIcon = {
                        TextButton(onClick = { showPassword = !showPassword }) {
                            Text(if (showPassword) "Hide" else "Show")
                        }
                    }
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    enabled = busy == null,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Black, contentColor = Color.White
                    ),
                    onClick = {
                        val validationError =
                            AuthValidation.emailPasswordError(
                                email, password, createMode
                            )
                        if (validationError != null) {
                            error = validationError; info = null
                        } else {
                            launchAuth("email") {
                                if (createMode) {
                                    auth.createAccountWithEmail(email, password)
                                } else {
                                    auth.signInWithEmail(email, password)
                                }
                            }
                        }
                    }
                ) {
                    if (busy == "email") {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp), color = Color.White
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        if (createMode) "Create account" else "Sign in",
                        fontWeight = FontWeight.SemiBold, fontSize = 16.sp
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        enabled = busy == null,
                        onClick = {
                            createMode = !createMode
                            error = null
                            info = if (createMode) {
                                "Naya account: apna email aur kam az kam " +
                                    "6 characters ka password likho, phir " +
                                    "upar Create account dabao."
                            } else {
                                "Pehle se account hai to email/password " +
                                    "likh kar upar Sign in dabao."
                            }
                        }
                    ) {
                        Text(
                            if (createMode) "Account hai? Sign in karo"
                            else "Naya account banao",
                            color = Color.Black
                        )
                    }
                    if (!createMode) {
                        TextButton(
                            enabled = busy == null,
                            onClick = {
                                val validationError =
                                    AuthValidation.emailError(email)
                                if (validationError != null) {
                                    error = validationError; info = null
                                } else {
                                    busy = "reset"; error = null; info = null
                                    scope.launch {
                                        try {
                                            val resetError =
                                                auth.sendPasswordReset(email)
                                            if (resetError == null) {
                                                info = "Password reset email " +
                                                    "bhej diya hai — apna " +
                                                    "inbox check karo."
                                            } else {
                                                error = resetError
                                            }
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            error = "Password reset nahi ho " +
                                                "saka. Dobara try karo."
                                        } finally {
                                            busy = null
                                        }
                                    }
                                }
                            }
                        ) {
                            Text("Forgot password", color = Color.Black)
                        }
                    }
                }
            }

            error?.let {
                Spacer(Modifier.height(16.dp))
                Text(
                    it, color = Color(0xFFD32F2F),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            info?.let {
                Spacer(Modifier.height(16.dp))
                Text(
                    it, color = Color(0xFF2E7D32),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(Modifier.height(14.dp))
            SignInPillButton(
                label = "Sign in with Facebook",
                busy = busy == "facebook",
                enabled = busy == null,
                icon = {
                    Box(
                        modifier = Modifier.size(24.dp).clip(CircleShape)
                            .background(Color(0xFF1877F2)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "f", color = Color.White, fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                },
                onClick = {
                    val act = activity()
                    if (act == null) {
                        error = "Sign-in could not start. Please try again."
                    } else {
                        // Facebook SDK khulta hai, sign-in user khud
                        // karta hai — kuch automate nahi hota. Meta
                        // config na ho to setup-pending message aata
                        // hai, crash kabhi nahi.
                        launchAuth("facebook") {
                            auth.signInWithFacebook(act)
                        }
                    }
                }
            )


            Spacer(Modifier.height(28.dp))
            val terms = buildAnnotatedString {
                append("Sign in karke aap ApexStudio ki ")
                pushStringAnnotation("privacy", APEX_PRIVACY_URL)
                withStyle(SpanStyle(color = Color(0xFF0097A7))) {
                    append("Privacy Policy")
                }
                pop()
                append(" se agree karte hain.")
            }
            ClickableText(
                text = terms,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Color(0xFF444444), textAlign = TextAlign.Center
                ),
                onClick = { offset ->
                    terms.getStringAnnotations("privacy", offset, offset)
                        .firstOrNull()?.let { openUrl(it.item) }
                }
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** CapCut-style pill option: icon left, label centred, thin outline. */
@Composable
private fun SignInPillButton(
    label: String,
    busy: Boolean,
    enabled: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp)
            .clip(RoundedCornerShape(50))
            .border(1.dp, Color(0xFFDDDDDD), RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(32.dp), contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp), color = Color.Black
                )
            } else {
                icon()
            }
        }
        Text(
            label,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            color = if (enabled) Color.Black else Color(0xFFAAAAAA),
            fontSize = 16.sp, fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.width(32.dp))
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
