package com.slayercompanion.player;

import com.google.common.annotations.VisibleForTesting;
import com.slayercompanion.data.GameData;
import com.slayercompanion.data.GameDataProvider;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;

/**
 * Reads the {@link PlayerProfile}: real levels, the quests the data refers to, diaries, spellbook, account type,
 * world membership and purchased slayer rewards.
 *
 * <p>Register on the event bus. Reads run on the client thread at most once per game tick, after a stat or var
 * changed (login syncs hundreds of vars; quest progress is stored in vars, and there is no quest event). Listeners
 * are called on the client thread, only when the profile actually differs. {@link #getProfile()} is safe from any
 * thread and is empty while logged out.</p>
 */
@Slf4j
@Singleton
public class PlayerProfileReader
{
	private final Client client;
	private final ClientThread clientThread;
	private final GameDataProvider dataProvider;
	private final List<Consumer<Optional<PlayerProfile>>> listeners = new CopyOnWriteArrayList<>();
	private final AtomicBoolean refreshScheduled = new AtomicBoolean();

	private volatile Optional<PlayerProfile> profile = Optional.empty();
	// Client thread only.
	static final int VAR_READ_INTERVAL_TICKS = 5;

	private boolean dirty;
	/** A var changed: quests, diaries and unlocks may have. Vars change nearly every tick, so these reads wait. */
	private boolean varsDirty;
	private int ticksSinceRead;

	@Inject
	public PlayerProfileReader(Client client, ClientThread clientThread, GameDataProvider dataProvider)
	{
		this.client = client;
		this.clientThread = clientThread;
		this.dataProvider = dataProvider;
	}

	public Optional<PlayerProfile> getProfile()
	{
		return profile;
	}

	/** Called on the client thread with each new profile (empty on logout). */
	public void addListener(Consumer<Optional<PlayerProfile>> listener)
	{
		listeners.add(listener);
	}

	public void removeListener(Consumer<Optional<PlayerProfile>> listener)
	{
		listeners.remove(listener);
	}

	/** For leak tests: listeners currently registered. */
	@VisibleForTesting
	public int listenerCount()
	{
		return listeners.size();
	}

	/** Schedules one read on the client thread, from any thread (plugin start, data loaded). */
	public void requestRefresh()
	{
		if (refreshScheduled.compareAndSet(false, true))
		{
			clientThread.invokeLater(() ->
			{
				refreshScheduled.set(false);
				refresh();
			});
		}
	}

	/** Forgets the profile without notifying, for plugin shutdown. */
	public void reset()
	{
		profile = Optional.empty();
		dirty = false;
		varsDirty = false;
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		dirty = true;
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		varsDirty = true;
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		ticksSinceRead++;
		// Levels (StatChanged) and login read on the next tick; var-only changes at most every few ticks, since
		// each read runs a client script per quest.
		if (dirty || (varsDirty && ticksSinceRead >= VAR_READ_INTERVAL_TICKS))
		{
			dirty = false;
			varsDirty = false;
			refresh();
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		switch (event.getGameState())
		{
			case LOGIN_SCREEN:
			case LOGIN_SCREEN_AUTHENTICATOR:
			case LOGGING_IN:
				dirty = false;
				varsDirty = false;
				publish(Optional.empty());
				break;
			case LOGGED_IN:
				// A hop or re-login with unchanged vars posts no VarbitChanged; read on the next tick regardless.
				dirty = true;
				break;
			default:
				break;
		}
	}

	private void refresh()
	{
		ticksSinceRead = 0;
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return;
		}
		publish(Optional.of(read(dataProvider.get())));
	}

	private PlayerProfile read(Optional<GameData> data)
	{
		PlayerProfile.PlayerProfileBuilder b = PlayerProfile.builder();
		for (Skill skill : Skill.values())
		{
			b.level(skill, client.getRealSkillLevel(skill));
		}
		b.combatLevel(Experience.getCombatLevel(
			client.getRealSkillLevel(Skill.ATTACK), client.getRealSkillLevel(Skill.STRENGTH),
			client.getRealSkillLevel(Skill.DEFENCE), client.getRealSkillLevel(Skill.HITPOINTS),
			client.getRealSkillLevel(Skill.MAGIC), client.getRealSkillLevel(Skill.RANGED),
			client.getRealSkillLevel(Skill.PRAYER)));

		if (data.isPresent())
		{
			// Quest#getState runs a client script: client thread only, not reentrant (never from a script callback).
			for (Quest quest : data.get().referencedQuests())
			{
				b.quest(quest, quest.getState(client));
			}
		}

		for (Map.Entry<Diary, ProfileVars.DiaryVar> e : ProfileVars.DIARIES.entrySet())
		{
			if (client.getVarbitValue(e.getValue().getVarbit()) == e.getValue().getCompleteValue())
			{
				b.diary(e.getKey());
			}
		}

		b.spellbook(ProfileVars.spellbook(client.getVarbitValue(VarbitID.SPELLBOOK)));
		int accountType = client.getVarbitValue(VarbitID.IRONMAN);
		b.accountType(ProfileVars.accountType(accountType).orElseGet(() ->
		{
			// Ironman mode then follows the user's config setting instead of auto-detection.
			log.debug("Unrecognised account type value {}; treating as a normal account", accountType);
			return AccountType.NORMAL;
		}));
		b.members(client.getWorldType().contains(WorldType.MEMBERS));
		readSlayerUnlocks(b);
		return b.build();
	}

	/**
	 * Every SlayerUnlock row the game has, by its bit; reading the table rather than our data keeps rewards our data
	 * does not mention (e.g. Broader Fletching) and survives the game moving bits around.
	 */
	private void readSlayerUnlocks(PlayerProfile.PlayerProfileBuilder b)
	{
		List<Integer> rows = client.getDBTableRows(DBTableID.SlayerUnlock.ID);
		if (rows == null)
		{
			return;
		}
		for (int row : rows)
		{
			Object[] bit = client.getDBTableField(row, DBTableID.SlayerUnlock.COL_BIT, 0);
			if (bit == null || bit.length == 0 || !(bit[0] instanceof Integer))
			{
				continue;
			}
			int n = (Integer) bit[0];
			OptionalInt varp = ProfileVars.unlockVarp(n);
			if (!varp.isPresent())
			{
				log.debug("Slayer unlock row {} uses bit {}, beyond the known varps; treated as not unlocked", row, n);
				continue;
			}
			if (ProfileVars.isUnlockBitSet(client.getVarpValue(varp.getAsInt()), n))
			{
				b.slayerUnlockRow(row);
			}
		}
	}

	private void publish(Optional<PlayerProfile> next)
	{
		if (next.equals(profile))
		{
			return;
		}
		profile = next;
		log.debug("Player profile: {}", next.map(p -> "combat " + p.getCombatLevel() + ", " + p.getQuests().size()
			+ " quests read, " + p.getDiaries().size() + " diaries, " + p.getSlayerUnlockRows().size()
			+ " slayer unlocks, " + p.getAccountType() + ", spellbook " + p.getSpellbook()).orElse("logged out"));
		for (Consumer<Optional<PlayerProfile>> listener : listeners)
		{
			listener.accept(next);
		}
	}
}
