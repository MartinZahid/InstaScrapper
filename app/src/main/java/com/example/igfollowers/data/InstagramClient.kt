package com.example.igfollowers.data

import com.example.igfollowers.model.ComparisonResult
import com.example.igfollowers.model.InstagramUser
import com.github.instagram4j.instagram4j.IGClient
import com.github.instagram4j.instagram4j.actions.users.UserAction
import com.github.instagram4j.instagram4j.models.user.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstagramClient {
    private var client: IGClient? = null

    suspend fun login(username: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val loggedClient = IGClient.builder()
                .username(username)
                .password(password)
                .login()
            client = loggedClient
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFollowers(): Result<List<InstagramUser>> = withContext(Dispatchers.IO) {
        try {
            val c = client ?: throw IllegalStateException("Not logged in")
            val followers = mutableListOf<InstagramUser>()
            var cursor: String? = null
            do {
                val feed = c.actions().users().userId(c.selfProfile.pk)
                    .followersFeed(cursor)
                followers.addAll(feed.profiles.map { it.toInstagramUser() })
                cursor = feed.cursor
            } while (cursor != null && followers.size < 5000)
            Result.success(followers)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFollowing(): Result<List<InstagramUser>> = withContext(Dispatchers.IO) {
        try {
            val c = client ?: throw IllegalStateException("Not logged in")
            val following = mutableListOf<InstagramUser>()
            var cursor: String? = null
            do {
                val feed = c.actions().users().userId(c.selfProfile.pk)
                    .followingFeed(cursor)
                following.addAll(feed.profiles.map { it.toInstagramUser() })
                cursor = feed.cursor
            } while (cursor != null && following.size < 5000)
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
        fullName = fullName ?: "",
        profilePicUrl = profilePicUrl ?: ""
    )
}
