package com.example.igfollowers.data

import com.example.igfollowers.model.ComparisonResult
import com.example.igfollowers.model.InstagramUser
import com.github.instagram4j.instagram4j.IGClient
import com.github.instagram4j.instagram4j.actions.users.UserAction
import com.github.instagram4j.instagram4j.models.user.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext

class InstagramClient {
    private var client: IGClient? = null

    suspend fun login(username: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            client = IGClient.builder()
                .username(username)
                .password(password)
                .login()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun getUserAction(): UserAction = withContext(Dispatchers.IO) {
        val c = client ?: throw IllegalStateException("Not logged in")
        val user = c.actions().users().info(c.selfProfile.pk!!).await()
        UserAction(c, user)
    }

    suspend fun getFollowers(): Result<List<InstagramUser>> = withContext(Dispatchers.IO) {
        try {
            val userAction = getUserAction()
            val followers = mutableListOf<InstagramUser>()
            for (page in userAction.followersFeed()) {
                followers.addAll(page.users.map { it.toInstagramUser() })
                if (!page.isMore_available() || followers.size >= 5000) break
            }
            Result.success(followers)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFollowing(): Result<List<InstagramUser>> = withContext(Dispatchers.IO) {
        try {
            val userAction = getUserAction()
            val following = mutableListOf<InstagramUser>()
            for (page in userAction.followingFeed()) {
                following.addAll(page.users.map { it.toInstagramUser() })
                if (!page.isMore_available() || following.size >= 5000) break
            }
            Result.success(following)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun compare(): Result<ComparisonResult> = withContext(Dispatchers.IO) {
        try {
            val followersResult = getFollowers()
            val followingResult = getFollowing()
            if (followersResult.isFailure) return@withContext Result.failure(followersResult.exceptionOrNull()!!)
            if (followingResult.isFailure) return@withContext Result.failure(followingResult.exceptionOrNull()!!)

            val followers = followersResult.getOrThrow()
            val following = followingResult.getOrThrow()

            val followerUsernames = followers.map { it.username }.toSet()
            val followingUsernames = following.map { it.username }.toSet()

            val notFollowingBack = following.filter { it.username !in followerUsernames }
            val notFollowedBy = followers.filter { it.username !in followingUsernames }

            Result.success(ComparisonResult(
                followers = followers,
                following = following,
                notFollowingBack = notFollowingBack,
                notFollowedBy = notFollowedBy
            ))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun Profile.toInstagramUser() = InstagramUser(
        pk = pk,
        username = username,
        fullName = full_name ?: "",
        profilePicUrl = profile_pic_url ?: ""
    )
}
