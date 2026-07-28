package com.example.igfollowers.model

data class ComparisonResult(
    val followers: List<InstagramUser>,
    val following: List<InstagramUser>,
    val notFollowingBack: List<InstagramUser>,
    val notFollowedBy: List<InstagramUser>
)
