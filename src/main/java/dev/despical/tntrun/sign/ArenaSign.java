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

import dev.despical.tntrun.arena.Arena;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.jetbrains.annotations.Nullable;

/**
 * @author Despical
 * <p>
 * Created at 12.12.2025
 */
public record ArenaSign(Arena arena, Block block) {

    /**
     * Returns the current sign, or {@code null} if the block was replaced.
     */
    @Nullable
    public Sign sign() {
        return block.getState() instanceof Sign sign ? sign : null;
    }
}
