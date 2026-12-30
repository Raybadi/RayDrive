package com.drdisagree.teledrive.domain.model


/** Photos of one person. [name] is empty until the user gives one. */
data class Person(val id: Long, val name: String, val photos: Int, val isHidden: Boolean)
