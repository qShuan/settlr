package com.example.settlr.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST

interface GroupApiService {

    /**
     * Fetches groups the current user belongs to, with embedded group_members.
     * RLS ensures only groups where the user is a member are returned.
     */
    @GET("rest/v1/groups?select=*,group_members(*)")
    suspend fun getGroups(): Response<List<GroupDto>>

    /**
     * Creates a new group.
     * Prefer: return=representation makes PostgREST return the created row.
     */
    @POST("rest/v1/groups")
    @Headers("Prefer: return=representation")
    suspend fun createGroup(
        @Body request: CreateGroupRequest
    ): Response<List<GroupDto>>

    /**
     * Adds a member to public.group_members.
     */
    @POST("rest/v1/group_members")
    suspend fun addGroupMember(
        @Body member: AddGroupMemberRequest
    ): Response<Void>
}
