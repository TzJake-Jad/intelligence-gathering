package com.tzjakejad.intelligencegathering.ui;

import com.tzjakejad.intelligencegathering.model.CurrentMeeting;
import com.tzjakejad.intelligencegathering.model.WorldStatus;
import com.tzjakejad.intelligencegathering.timer.SpawnPredictor;
import java.util.List;

/**
 * Read/act surface the {@link IntelligenceGatheringPanel} uses, keeping the Swing panel decoupled from
 * the plugin's event wiring.
 */
public interface IntelligenceGatheringController
{
	CurrentMeeting getCurrentMeeting();

	/** Worlds visited this cycle, sorted for display. */
	List<WorldStatus> getWorldStatuses();

	int getCurrentWorld();

	boolean isSafeWorldsOnly();

	void hop(int world);

	/** Favourite worlds in the order the user entered them. */
	List<Integer> getFavouriteWorlds();

	/** Add the world to the favourites, or remove it if it is already one. */
	void toggleFavourite(int world);

	/** Whether the spawn prediction section is enabled in the config. */
	boolean isSpawnPredictionShown();

	/** The session's spawn prediction, or null until a spawn has been watched this login. */
	SpawnPredictor.Prediction getSpawnPrediction();

	/** Minutes the board posts a meeting ahead of its spawn; 0 while still unknown. */
	int getBoardLeadMinutes();

	/** True when the board lead comes from board reads rather than a value set in the config. */
	boolean isBoardLeadLearned();

	/** Discard the session's spawn observations, e.g. after a missed or bad spawn. */
	void resetSpawnPrediction();

	/**
	 * Why the panel is empty even though a notice board was read successfully, or null when there is
	 * no such explanation. A meeting discarded by the tracking filters is otherwise indistinguishable
	 * from one that never parsed.
	 */
	String getFilterNotice();

	/** Share code for the current cycle, or null when there is no meeting to share. */
	String exportShareCode();

	/**
	 * Apply a pasted share code.
	 *
	 * @return null once the import is under way, or a message to show the user if the code was
	 *     rejected. Validation is synchronous so the panel can report the reason immediately; the
	 *     state change itself is handed to the client thread.
	 */
	String importShareCode(String code);
}
