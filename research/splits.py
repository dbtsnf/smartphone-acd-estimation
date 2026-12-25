"""Assign all observations of a patient to one partition."""
import random


def split_patients(patient_ids, seed):
    ids = sorted(set(patient_ids))
    if len(ids) < 3 or any(not key.strip() for key in ids):
        raise ValueError("Need nonempty patient IDs and at least three patients")
    random.Random(seed).shuffle(ids)
    n = max(1, round(len(ids) * 0.15))
    return {"train": ids[2*n:], "validation": ids[n:2*n], "test": ids[:n]}
