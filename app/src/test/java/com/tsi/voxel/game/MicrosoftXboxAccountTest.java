package com.tsi.voxel.game;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import static org.junit.Assert.*;

public class MicrosoftXboxAccountTest {
    @Test
    public void buildsXboxAuthorizationHeaderWithoutLosingTokenCharacters() {
        assertEquals("XBL3.0 x=user-hash;eyJ.token.signature",
                MicrosoftXboxAccount.buildAuthorizationHeader("user-hash", "eyJ.token.signature"));
    }

    @Test
    public void extractsGamertagAndXuidFromXstsClaims() throws Exception {
        JsonObject response = JsonParser.parseString(
                "{\"DisplayClaims\":{\"xui\":[{\"uhs\":\"hash\","
                        + "\"xid\":\"123456789\",\"gtg\":\"VoxelPlayer\"}]}}")
                .getAsJsonObject();

        JsonObject claims = MicrosoftXboxAccount.firstXuiClaim(response);
        assertEquals("hash", claims.get("uhs").getAsString());
        assertEquals("123456789", claims.get("xid").getAsString());
        assertEquals("VoxelPlayer", claims.get("gtg").getAsString());
    }

    @Test
    public void parsesProfileGamertagFromSettingsArray() {
        JsonObject profile = JsonParser.parseString(
                "{\"settings\":[{\"id\":\"Gamertag\",\"value\":\"FriendOne\"},"
                        + "{\"id\":\"GameDisplayName\",\"value\":\"Friend One\"}]}")
                .getAsJsonObject();

        assertEquals("FriendOne", MicrosoftXboxAccount.parseGamertag(profile));
    }

    @Test
    public void buildsOfficialXboxProfileUrlForAddingAFriend() throws Exception {
        assertEquals("https://www.xbox.com/en-US/play/user/Friend%20One",
                MicrosoftXboxAccount.getOfficialProfileUrl("Friend One"));
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsProfileUrlPathInjection() throws Exception {
        MicrosoftXboxAccount.getOfficialProfileUrl("../another-user");
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingXstsUserHash() {
        MicrosoftXboxAccount.buildAuthorizationHeader("", "token");
    }
}
