/*
 * TNT Run - A fast-paced parkour minigame for Minecraft.
 * Copyright (C) 2026  Berke Akçen
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package dev.despical.tntrun.sign;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Rotatable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * @author Despical
 * <p>
 * Created at 26.12.2026
 */
class SignManagerTest {

    @Test
    void readsRotationForStandingAndHangingSigns() {
        Rotatable data = mock(Rotatable.class);
        when(data.getRotation()).thenReturn(BlockFace.SOUTH_SOUTH_EAST);

        assertEquals(BlockFace.SOUTH_SOUTH_EAST, SignManager.directionOf(data));
    }

    @Test
    void readsFacingForWallSigns() {
        Directional data = mock(Directional.class);
        when(data.getFacing()).thenReturn(BlockFace.EAST);

        assertEquals(BlockFace.EAST, SignManager.directionOf(data));
    }

    @Test
    void otherBlockDataHasNoFacing() {
        assertEquals(BlockFace.SELF, SignManager.directionOf(mock(BlockData.class)));
    }

    @Test
    void replacedSignCanBeRemovedOnTheNextRefresh() {
        Block block = mock(Block.class);
        Sign sign = mock(Sign.class);
        when(block.getState()).thenReturn(sign, mock(BlockState.class));

        ArenaSign entry = new ArenaSign(null, block);
        assertSame(sign, entry.sign());
        assertNull(entry.sign());
    }
}
