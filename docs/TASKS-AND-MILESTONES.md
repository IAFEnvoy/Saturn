# Task scheduling, milestones, and entity ability grants

## Task scheduling

`TaskScheduler` is a server-side runtime owned by the calling mod. Submit a
`TaskScheduler.Task` with a stable ID, channel, priority, interruption policy,
timeout, and cooldown, then tick it with the level's game time. Lower priority
numbers run first. Each channel advances once per tick. A task's timeout
includes time spent queued or paused. Cooldown begins when the task is accepted.

Implement `TaskExecution` for tasks such as movement or harvesting. A readiness
check must be free of side effects. Release movement or other claims in the pause
and stop callbacks. Use `tick(channel, gameTime)` when a vanilla goal owns that
channel, `pause(channel)` when it loses control, and `cancelAll()` when the owner
unloads. A `TimelineTask` adapter lets the scheduler drive an existing
`TimelineRunner`. The caller can save the runner's snapshot.

## Milestones

Create `data/example/saturn/milestone/ten_hits_taken.json` to count a living entity's
damage taken signals:

```json
{
  "trigger": { "type": "saturn:hurt" },
  "count": 10,
  "entity_action": { "type": "saturn:heal", "amount": 4 }
}
```

Put reusable groups in `data/example/tags/saturn/milestone/guard.json`. The
calling mod supplies milestone IDs or tags from its entity definition and calls
`MilestoneService.bind` inside its `TriggerRehydrateEvent` listener. Binding
replaces the entity's milestone subscriptions. Events count once each; progress
and completion are saved in the entity attachment.

Hosts that own progress on an item, block, or offline record can save
`MilestoneProgress` themselves and use `MilestoneService.record` with named
milestone holders and an explicit positive increment. It saves all changes
before executing actions. `entity_action` runs on the signal actor and
`bi_entity_action` runs on its actor and target when both are present. With an
actorless signal, an unconditional milestone can still complete.

## Entity ability grants

Create `data/example/saturn/entity_ability_grant/guard.json` to grant an ability
or ability tag to matching living entities:

```json
{
  "entity_types": ["minecraft:iron_golem"],
  "abilities": ["#example:guard_skills"]
}
```

`entity_types` accepts entity types and entity-type tags. Omitting it allows all
living entity types. The optional `condition` is checked against the entity.
Saturn reconciles sources on entity join and during server-start and reload
rehydration. For conditions that change at runtime, call
`AbilityGrantService.recalculate(entity)` after the driving state changes.
Each rule owns its own source. An ability granted by another source stays
available when this rule stops matching.
